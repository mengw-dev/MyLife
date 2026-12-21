import { computed, nextTick, provide, onScopeDispose, ref, watch, type InjectionKey } from 'vue'
import { useRouter } from 'vue-router'
import { reducedMotion } from '@/shared/composables/useMotionPreference'
import { useAuthStore } from '@/stores/auth'
import { inPlaceTurnKey, bookInMotion, bookPage, isCoverRequested } from './turnState'
import { captureSpread } from './stackTurn'
import { useJourneyMotion } from '@/modules/timeline/composables/useJourneyPreferences'
import { isCatalogView } from '@/modules/library/catalog'
import { useReadingModes } from './readingModes'
import { turnPlan } from './turnGeometry'
import { prepareSeal, type Seal } from './bookSeal'

const scroll = new Set(['timeline', 'timeline-year', 'timeline-month'])

export const bookPassageKey: InjectionKey<ReturnType<typeof useBookPassage>['props']> = Symbol('book-passage')

// 目录与正文分属两个布局，由应用根组件承接翻页。只保留当前画面和页码差，不复制或请求中间各日的内容。
export function useBookPassage() {
  const reading = useReadingModes()
  const animateJourney = useJourneyMotion(reading)
  const router = useRouter()
  const auth = useAuthStore()
  const busy = ref(false)
  const swapping = ref(false)
  const indexTurn = ref(false)
  let toIndex = false
  let plan = turnPlan(0)
  const sealing = ref(false)
  let returning = false, departing = false
  let frame = 0
  let release: (() => void) | undefined
  let fallback = 0
  let spread: ReturnType<typeof captureSpread>
  let seal: Seal
  let arriving: HTMLElement | undefined

  function finish() {
    cancelAnimationFrame(frame)
    clearTimeout(fallback)
    const focus = seal && document.activeElement === document.body
    const cover = arriving?.querySelector<HTMLButtonElement>('.cover')
    spread?.remove()
    spread = undefined
    seal?.remove()
    seal = undefined
    arriving?.removeAttribute('inert')
    arriving?.removeAttribute('data-sealing')
    arriving = undefined
    if (focus) cover?.focus({ preventScroll: true })
    if (busy.value) bookInMotion.value = false
    busy.value = false
    const done = release
    release = undefined
    done?.()
  }

  function run(duration: number, paint: (progress: number) => void, complete = finish) {
    let start: number | undefined
    function draw(now: number) {
      start ??= now
      const progress = Math.min(1, (now - start) / duration)
      paint(progress)
      if (progress < 1) frame = requestAnimationFrame(draw)
      else complete()
    }
    frame = requestAnimationFrame(draw)
  }

  function turnInPlace(delta: number, target: 'day' | 'index') {
    finish()
    if (!reading.animateTurns || document.hidden || reducedMotion.value) return
    const current = document.querySelector<HTMLElement>(target === 'day' ? '[data-yearbook-page]' : '[data-book-index]')
    if (!current || current.hasAttribute('data-printing')) return
    plan = turnPlan(delta)
    spread = captureSpread(current, plan)
    if (!spread) return
    returning = sealing.value = false
    toIndex = target === 'index'
    begin(true)
  }
  provide(inPlaceTurnKey, turnInPlace)

  const off = router.afterEach((to, from, failure) => {
    if (failure) return
    if (to.path === from.path) {
      if (to.name === 'library' && !isCatalogView(to.query, reading.modes.library)) return
      const delta = to.name === 'library' && (to.query.at || to.query.until)
        ? to.query.until ? -1 : Math.sign(Number(to.query.at) - Number(from.query.at || from.query.until || 1))
        : Number(to.query.page || 1) - Number(from.query.page || 1)
      if (delta && (to.name === 'library' || to.name === 'search') &&
          ['q', 'types', 'chapter', 'from', 'to', 'stageId'].every(key => from.query[key] === to.query[key])) {
        turnInPlace(delta, 'index')
      }
      return
    }
    finish()
    const fromDay = from.name === 'timeline-day', toDay = to.name === 'timeline-day'
    departing = scroll.has(String(from.name)) && toDay
    returning = fromDay && scroll.has(String(to.name))
    const fromIndex = toDay && ((from.name === 'library' && to.query.source === 'catalog' && isCatalogView(from.query, reading.modes.library)) ||
      (from.name === 'search' && to.query.source === 'search' && reading.modes.search))
    toIndex = fromDay && ((to.name === 'library' && from.query.source === 'catalog' && isCatalogView(to.query, reading.modes.library)) ||
      (to.name === 'search' && from.query.source === 'search' && reading.modes.search))
    indexTurn.value = fromIndex || toIndex
    sealing.value = returning && isCoverRequested(to.fullPath, auth.generation)
    swapping.value = indexTurn.value || departing || returning || (fromDay && toDay)
    if (!swapping.value || document.hidden || reducedMotion.value) return
    const motion = departing || returning ? animateJourney.value : reading.animateTurns
    if (!motion || (fromDay && !reading.bookFor(from.query.source)) ||
        (toDay && !reading.bookFor(to.query.source))) return
    if (indexTurn.value) {
      plan = turnPlan(fromIndex ? 1 : -1, 'journey')
    } else {
      const start = fromDay ? bookPage(from.params.date) : 0
      const end = toDay ? bookPage(to.params.date) : 0
      if (!sealing.value && ((fromDay && !start) || (toDay && !end))) return
      const discovery = departing ? to.query.temporary : from.query.temporary
      const passage = departing || returning
      plan = turnPlan(end - start, passage ? (discovery ? 'discovery' : 'journey') : 'page')
    }
    if (!sealing.value && !plan.count) return
    if (sealing.value) {
      const current = document.querySelector<HTMLElement>('[data-yearbook-page]')
      if (!current || !(seal = prepareSeal(current))) return
    }
    if (!sealing.value) {
      // 在路由卸载前保留原色画面，进出正文都只翻一次。
      const current = document.querySelector<HTMLElement>(departing
        ? '.journey-page .journey-viewport' : fromIndex ? '[data-book-index]' : '[data-yearbook-page]')
      if (!current || !(spread = captureSpread(current, plan))) return
    }
    begin(indexTurn.value)
  })

  function begin(manual: boolean) {
    busy.value = bookInMotion.value = true
    fallback = window.setTimeout(finish, plan.duration + 2200)
    // 跨布局时没有共同的 Transition，等待目标布局挂载，再沿用正文翻页。
    if (manual) {
      const snapshot = spread
      void nextTick(() => {
        if (!busy.value || snapshot !== spread) return
        const target = document.getElementById('main-content')
        if (target) enter(target)
        else finish()
      })
    }
  }

  function enter(el: Element, done?: () => void) {
    if (!busy.value) return done?.()
    release = done
    arriving = el as HTMLElement
    // 翻页时阻止下层按钮和弹窗穿透，仍可按 Esc 结束动画。
    arriving.setAttribute('inert', '')
    if (sealing.value) {
      // 两版挂在同一个渲染帧内。前盖用目标路由的真实封面，落处也取它的实际位置。
      arriving.setAttribute('data-sealing', '')
      const deadline = performance.now() + 580
      function seekCover() {
        const cover = el.querySelector<HTMLElement>('.yearbook-opening.closed .cover')
        if (cover && seal?.prepareCover(cover)) return run(900, t => seal?.paint(t), () => {
          // 先实际绘制与真封面等宽的最后一帧，再交回可交互封面。
          frame = requestAnimationFrame(() => { frame = requestAnimationFrame(finish) })
        })
        if (performance.now() < deadline) frame = requestAnimationFrame(seekCover)
        else finish()
      }
      frame = requestAnimationFrame(seekCover)
      return
    }
    const deadline = performance.now() + 450
    function seekPage() {
      const view = el.querySelector<HTMLElement>(returning ? '.journey-viewport' : toIndex ? '[data-book-index]' : '[data-yearbook-page]')
      const printing = view?.hasAttribute('data-printing') || view?.querySelector('.day-leaf:first-of-type[data-printing]')
      const ready = !returning || (view?.querySelector('.node-dot') &&
        Array.from(view.querySelectorAll<HTMLImageElement | HTMLCanvasElement>('[data-paper-layer]'))
          .some(layer => layer instanceof HTMLImageElement ? layer.naturalWidth > 0 : layer.width > 0))
      if ((!view || printing || !ready) && performance.now() < deadline) {
        frame = requestAnimationFrame(seekPage)
        return
      }
      if (!view || !spread || !ready) return finish()
      run(plan.duration, spread.turn(view))
    }
    frame = requestAnimationFrame(seekPage)
  }

  const props = computed(() => indexTurn.value ? { css: false } : swapping.value
    ? { css: false, mode: sealing.value ? 'default' as const : 'out-in' as const,
      onEnter: enter, onEnterCancelled: finish }
    : { mode: 'out-in' as const })
  function escape(event: KeyboardEvent) {
    if (busy.value && event.key === 'Escape') finish()
  }
  watch([reducedMotion, () => auth.generation], finish, { flush: 'sync' })
  window.addEventListener('resize', finish)
  window.addEventListener('keydown', escape)
  document.addEventListener('visibilitychange', finish)
  onScopeDispose(() => {
    off()
    finish()
    window.removeEventListener('resize', finish)
    window.removeEventListener('keydown', escape)
    document.removeEventListener('visibilitychange', finish)
  })
  return { props }
}
