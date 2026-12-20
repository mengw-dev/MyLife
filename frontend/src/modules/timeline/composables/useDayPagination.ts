import { inject, onScopeDispose, ref, watch, type Ref } from 'vue'
import { inPlaceTurnKey } from '@/modules/yearbook/turnState'
import { daySpreadCount } from '../utils/dayBook'

export function useDayPagination(book: Ref<boolean>, focused: Ref<string | undefined>, inlineId: Ref<string | undefined>) {
  const reader = ref<HTMLElement>()
  const paper = ref<HTMLElement>()
  const writing = ref(false)
  const part = ref(0)
  const parts = ref(1)
  const animate = inject(inPlaceTurnKey, undefined)
  let step = 0
  // 逆向翻阅时按距末页的距离定位，前面的篇目异步展开后仍停在刚翻到的内容上。
  let fromEnd: number | undefined = window.history.state?.dayEnd ? 0 : undefined
  let followTarget = true
  let frame = 0
  let editing: Element | null = null

  function show(position: number) {
    part.value = Math.max(0, Math.min(position, parts.value - 1))
    paper.value?.style.setProperty('--offset-x', -part.value * step + 'px')
  }

  function locate(target: Element) {
    const flow = paper.value?.firstElementChild
    if (!flow || !step) return
    const x = target.getBoundingClientRect().left - flow.getBoundingClientRect().left
    show(Math.floor((x + 1) / step))
  }

  function onFocus(event: FocusEvent) {
    if (!step || !(event.target instanceof HTMLElement) || event.target.matches('.day-leaf')) return
    fromEnd = undefined
    followTarget = false
    locate(event.target)
  }

  // 先尝试短篇原版式。放不下时让浏览器按实际字体、图片和纸面高度分栏，保留原 DOM 和编辑状态。
  function measure() {
    const el = reader.value, viewport = paper.value
    const flow = viewport?.firstElementChild
    if (!book.value || !el || !viewport || !flow) return
    viewport.removeAttribute('data-paginated')
    step = 0
    const editor = el.querySelector('.inline-editor:not([data-opening]), .afterthoughts form')
    writing.value = !!editor
    if (inlineId.value || editor) {
      if (editor && editor !== editing) editor.scrollIntoView({ block: 'nearest' })
      editing = editor
      return
    }
    editing = null
    el.scrollTop = 0
    if (flow.childElementCount <= 2 && el.scrollHeight <= el.clientHeight + 1) {
      parts.value = 1
      show(0)
      return
    }
    viewport.setAttribute('data-paginated', '')
    const { width, height } = viewport.getBoundingClientRect()
    viewport.style.setProperty('--leaf-height', height + 'px')
    const gap = parseFloat(getComputedStyle(flow).columnGap)
    step = width + gap
    parts.value = daySpreadCount(flow.scrollWidth, width, gap)
    show(fromEnd === undefined ? part.value : parts.value - 1 - fromEnd)
    if (followTarget && focused.value) {
      const entry = Array.from(flow.querySelectorAll<HTMLElement>('[data-reading-id]'))
        .find(row => row.dataset.readingId === focused.value)
      const header = entry?.querySelector('header')
      if (header) locate(header)
    }
  }

  function schedule() {
    cancelAnimationFrame(frame)
    frame = requestAnimationFrame(measure)
  }

  watch([book, paper], ([enabled, viewport], _, cleanup) => {
    const el = reader.value
    if (!enabled || !viewport || !el) {
      writing.value = false
      part.value = step = 0
      parts.value = 1
      return
    }
    const resize = new ResizeObserver(schedule)
    resize.observe(el)
    const changes = new MutationObserver(schedule)
    changes.observe(el, { childList: true, subtree: true, characterData: true })
    document.fonts.addEventListener('loadingdone', schedule)
    el.addEventListener('load', schedule, true)
    measure()
    cleanup(() => {
      resize.disconnect()
      changes.disconnect()
      document.fonts.removeEventListener('loadingdone', schedule)
      el.removeEventListener('load', schedule, true)
      viewport.removeAttribute('data-paginated')
    })
  }, { flush: 'post' })
  watch(inlineId, schedule, { flush: 'post' })
  watch(focused, () => {
    followTarget = true
    fromEnd = undefined
    schedule()
  })
  onScopeDispose(() => cancelAnimationFrame(frame))

  function turnPart(delta: number) {
    if (part.value + delta < 0 || part.value + delta >= parts.value) return false
    animate?.(delta, 'day')
    followTarget = false
    show(part.value + delta)
    fromEnd = delta < 0 ? parts.value - 1 - part.value : undefined
    return true
  }

  function resetPosition() {
    fromEnd = undefined
    followTarget = true
    show(0)
  }

  return { reader, paper, part, parts, writing, turnPart, onFocus, resetPosition }
}
