import { computed, onScopeDispose, ref, watch } from 'vue'
import { useRouter } from 'vue-router'
import { reducedMotion } from '@/shared/composables/useMotionPreference'
import { useAuthStore } from '@/stores/auth'
import { bookInMotion, bookPage, isCoverRequested } from './turnState'
import { captureSpread } from './stackTurn'
import { landscape, prepareCanvas, wash } from './turnCanvas'
import { useReadingModes } from './readingModes'
import { turnPlan } from './turnGeometry'
import { prepareSeal, type Seal } from './bookSeal'

const scroll = new Set(['timeline', 'timeline-year', 'timeline-month'])

// 用长驻布局承接两个路由。只保留风景纸样和页码差，不复制或请求中间各日的内容。
export function useBookPassage() {
  const reading = useReadingModes()
  let returnDate = ''
  const router = useRouter()
  const auth = useAuthStore()
  const busy = ref(false)
  const swapping = ref(false)
  let plan = turnPlan(0)
  const sealing = ref(false)
  let returning = false, departing = false
  let frame = 0
  let layer: ReturnType<typeof prepareCanvas>
  let scene: ReturnType<typeof landscape>
  let release: (() => void) | undefined
  let fallback = 0
  let spread: ReturnType<typeof captureSpread>
  let seal: Seal
  let arriving: HTMLElement | undefined

  function finish() {
    cancelAnimationFrame(frame)
    clearTimeout(fallback)
    const focus = seal && (document.activeElement === document.body || document.activeElement?.matches('.skip-passage'))
    const cover = arriving?.querySelector<HTMLButtonElement>('.cover')
    spread?.remove()
    spread = undefined
    seal?.remove()
    seal = undefined
    arriving?.removeAttribute('inert')
    arriving?.removeAttribute('data-sealing')
    arriving = undefined
    if (focus) cover?.focus({ preventScroll: true })
    layer?.canvas.remove()
    layer = scene = undefined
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

  const off = router.afterEach((to, from, failure) => {
    if (failure || to.path === from.path) return
    finish()
    const fromDay = from.name === 'timeline-day', toDay = to.name === 'timeline-day'
    departing = scroll.has(String(from.name)) && toDay
    returning = fromDay && scroll.has(String(to.name))
    sealing.value = returning && isCoverRequested(to.fullPath, auth.generation)
    swapping.value = departing || returning || (fromDay && toDay)
    if (!swapping.value || document.hidden || reducedMotion.value) return
    if (!reading.animate || (fromDay && !reading.bookFor(from.query.source)) ||
        (toDay && !reading.bookFor(to.query.source)) || ((departing || returning) && !reading.modes.journey)) return
    returnDate = String(from.params.date)
    const start = fromDay ? bookPage(from.params.date) : 0
    const end = toDay ? bookPage(to.params.date) : 0
    if (!sealing.value && ((fromDay && !start) || (toDay && !end))) return
    plan = turnPlan(end - start)
    if (!sealing.value && !plan.count) return
    if (sealing.value) {
      const current = document.querySelector<HTMLElement>('[data-yearbook-page]')
      if (!current || !(seal = prepareSeal(current))) return
    }
    if (departing) {
      const viewport = document.querySelector<HTMLElement>('.journey-page .journey-viewport')
      if (viewport) scene = landscape(viewport, String(to.params.date))
    }
    if (fromDay && !sealing.value) {
      const current = document.querySelector<HTMLElement>('[data-yearbook-page]')
      if (current) spread = captureSpread(current, plan)
    }
    busy.value = bookInMotion.value = true
    fallback = window.setTimeout(finish, plan.duration + 2200)
  })

  function leave(el: Element, done: () => void) {
    if (!busy.value) return done()
    if (sealing.value) return done()
    const view = el.querySelector<HTMLElement>(departing ? '.journey-viewport' : '[data-yearbook-page]')
    if (!view) return done()
    el.setAttribute('inert', '')
    release = done
    if (departing && scene && (layer = prepareCanvas(view))) {
      run(530, t => wash(layer!, scene!, t), () => {
        spread = captureSpread(layer!.canvas, plan)
        release = undefined
        done()
      })
    } else {
      release = undefined
      done()
    }
  }

  function enter(el: Element, done: () => void) {
    if (!busy.value) return done()
    release = done
    arriving = el as HTMLElement
    // 翻页时只保留布局上的跳过入口，防止下层按钮和弹窗穿透正在翻动的书页。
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
      const view = el.querySelector<HTMLElement>(returning ? '.journey-viewport' : '[data-yearbook-page]')
      const printing = view?.hasAttribute('data-printing') || view?.querySelector('.day-leaf:first-of-type[data-printing]')
      const ready = !returning || (view?.querySelector('.node-dot') &&
        Array.from(view.querySelectorAll<HTMLImageElement | HTMLCanvasElement>('[data-paper-layer]'))
          .some(layer => layer instanceof HTMLImageElement ? layer.naturalWidth > 0 : layer.width > 0))
      if ((!view || printing || !ready) && performance.now() < deadline) {
        frame = requestAnimationFrame(seekPage)
        return
      }
      layer?.canvas.remove()
      layer = undefined
      if (!view || !spread || !ready) return finish()
      if (returning) {
        scene = landscape(view, returnDate)
        if (!scene || !(layer = prepareCanvas(view))) return finish()
        wash(layer, scene, 1, false)
      }
      const paint = spread.turn(layer?.canvas ?? view)
      run(plan.duration, paint, () => {
        spread?.remove()
        spread = undefined
        if (!returning || !scene) return finish()
        run(570, t => wash(layer!, scene!, 1 - t, false))
      })
    }
    frame = requestAnimationFrame(seekPage)
  }

  const props = computed(() => swapping.value
    ? { css: false, mode: sealing.value ? 'default' as const : 'out-in' as const,
      onLeave: leave, onEnter: enter, onEnterCancelled: finish, onLeaveCancelled: finish }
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
  return { busy, props, finish }
}
