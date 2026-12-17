import { computed, onScopeDispose, ref, watch } from 'vue'
import { useRouter } from 'vue-router'
import { reducedMotion } from '@/shared/composables/useMotionPreference'
import { useAuthStore } from '@/stores/auth'
import { bookInMotion, bookPage, isCoverRequested } from './turnState'
import { drawTurn, landscape, prepareCanvas, wash } from './turnCanvas'
import { turnPlan } from './turnGeometry'

const scroll = new Set(['timeline', 'timeline-year', 'timeline-month'])

// 用长驻布局承接两个路由。只保留风景纸样和页码差，不复制或请求中间各日的内容。
export function useBookPassage() {
  const router = useRouter()
  const auth = useAuthStore()
  const busy = ref(false)
  const swapping = ref(false)
  let plan = turnPlan(0)
  let returning = false, sealing = false, departing = false
  let frame = 0
  let layer: ReturnType<typeof prepareCanvas>
  let scene: ReturnType<typeof landscape>
  let release: (() => void) | undefined
  let fallback = 0
  let fold: Animation | undefined

  function finish() {
    cancelAnimationFrame(frame)
    clearTimeout(fallback)
    fold?.cancel()
    fold = undefined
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
    sealing = returning && isCoverRequested(to.fullPath, auth.generation)
    swapping.value = departing || returning || (fromDay && toDay)
    if (!swapping.value || document.hidden || reducedMotion.value) return
    const start = fromDay ? bookPage(from.params.date) : 0
    const end = toDay ? bookPage(to.params.date) : 0
    if (!sealing && ((fromDay && !start) || (toDay && !end))) return
    plan = turnPlan(end - start)
    if (!sealing && !plan.count) return
    if (departing) {
      const viewport = document.querySelector<HTMLElement>('.journey-page .journey-viewport')
      if (viewport) scene = landscape(viewport)
    }
    busy.value = bookInMotion.value = true
    fallback = window.setTimeout(finish, plan.duration + 2200)
  })

  function leave(el: Element, done: () => void) {
    if (!busy.value) return done()
    const view = el.querySelector<HTMLElement>(departing ? '.journey-viewport' : '[data-yearbook-page]')
    if (!view) return done()
    el.setAttribute('inert', '')
    release = done
    if (sealing) {
      // 在正在看的正文上收书，不再经过彩色长卷。
      fold = view.animate([
        { transform: 'perspective(1800px) rotateY(0)', filter: 'brightness(1)' },
        { transform: 'perspective(1800px) rotateY(10deg) scaleX(.83)', offset: .58 },
        { transform: 'perspective(1800px) rotateY(0) scaleX(.52)', filter: 'brightness(.72)' },
      ], { duration: 850, fill: 'forwards', easing: 'cubic-bezier(.4,0,.2,1)' })
      run(850, () => {}, finish)
      return
    }
    if (departing && scene && (layer = prepareCanvas(view))) {
      run(670, t => wash(layer!, scene!, t), () => {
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
    frame = requestAnimationFrame(() => {
      const view = el.querySelector<HTMLElement>(returning ? '.journey-viewport' : '[data-yearbook-page]')
      layer?.canvas.remove()
      if (!view || !(layer = prepareCanvas(view))) return finish()
      if (returning) scene = landscape(view)
      const runTurn = (t: number) => drawTurn(layer!, plan, t, returning ? undefined : scene?.paper)
      runTurn(0)
      run(plan.duration, t => {
        runTurn(t)
        if (returning && scene && t > .8) {
          const { ctx, width, height } = layer!
          ctx.globalAlpha = (t - .8) * 5
          if (scene.paper) ctx.drawImage(scene.paper, 0, 0, width, height)
          ctx.globalAlpha = 1
        }
      }, () => {
        if (!returning || !scene) return finish()
        run(730, t => wash(layer!, scene!, 1 - t))
      })
    })
  }

  const props = computed(() => swapping.value
    ? { css: false, onLeave: leave, onEnter: enter, onEnterCancelled: finish, onLeaveCancelled: finish }
    : {})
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
