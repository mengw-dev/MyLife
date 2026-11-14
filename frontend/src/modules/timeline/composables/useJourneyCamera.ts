import { onBeforeUnmount, ref, watch, type Ref } from 'vue'
import { anchoredZoom, clamp, constrain, MAX_SCALE, minScale, timeAt, type CameraPosition } from '../utils/journeyTime'

/** Owns all camera movement; data loading and router history observe settled snapshots only. */
export function useJourneyCamera(width: Ref<number>, reduced: Ref<boolean>, settled: (value: CameraPosition) => void) {
  const position = ref<CameraPosition>({ center: 0, scale: .65 })
  const dragging = ref(false), moving = ref(false)
  let frame = 0, timer: ReturnType<typeof setTimeout> | undefined, suppressUntil = 0
  let targetScale = .65, zooming = false
  let pointer: { id: number; x: number; y: number; last: number; time: number; velocity: number; center: number; moved: boolean; element: HTMLElement } | undefined
  const commit = (value: CameraPosition) => { position.value = constrain(value, width.value) }
  function finish() { moving.value = false; zooming = false; settled({ ...position.value }) }
  function stop() { cancelAnimationFrame(frame); frame = 0; clearTimeout(timer); moving.value = false; zooming = false; targetScale = position.value.scale }
  function cancel() {
    stop()
    const p = pointer; pointer = undefined; dragging.value = false
    if (p?.element.hasPointerCapture(p.id)) p.element.releasePointerCapture(p.id)
  }
  function restore(value: CameraPosition) { cancel(); commit(value); targetScale = position.value.scale }
  function fly(value: CameraPosition, animate = true) {
    cancel()
    const from = { ...position.value }, to = constrain(value, width.value)
    if (reduced.value || !animate) { commit(to); finish(); return }
    moving.value = true
    const began = performance.now()
    function tick(now: number) {
      const t = Math.min(1, (now - began) / 380), ease = 1 - (1 - t) ** 3
      commit({ center: from.center + (to.center - from.center) * ease, scale: Math.exp(Math.log(from.scale) + Math.log(to.scale / from.scale) * ease) })
      if (t < 1) frame = requestAnimationFrame(tick); else { frame = 0; targetScale = to.scale; finish() }
    }
    frame = requestAnimationFrame(tick)
  }
  function zoom(factor: number, x = width.value / 2) {
    const next = anchoredZoom(position.value, position.value.scale * factor, x, width.value)
    fly(next)
  }
  function wheel(e: WheelEvent) {
    if (e.ctrlKey || e.metaKey || pointer || (e.target as Element).closest('input,select,textarea,[data-no-camera]')) return
    if (!e.cancelable) return
    e.preventDefault()
    const element = e.currentTarget as HTMLElement
    if (Math.abs(e.deltaX) > Math.abs(e.deltaY)) {
      stop(); commit({ ...position.value, center: position.value.center + clamp(e.deltaX, -200, 200) / position.value.scale })
      timer = setTimeout(finish, 180); return
    }
    const unit = e.deltaMode === 1 ? 16 : e.deltaMode === 2 ? element.clientHeight : 1
    const delta = clamp(e.deltaY * unit, -240, 240)
    const x = e.clientX - element.getBoundingClientRect().left
    const anchor = timeAt(x, position.value, width.value)
    // Accumulate into one target rather than queue animations. Re-anchor from the displayed camera.
    targetScale = clamp((zooming ? targetScale : position.value.scale) * Math.exp(-delta * .0035), minScale(width.value), MAX_SCALE)
    cancelAnimationFrame(frame); clearTimeout(timer)
    moving.value = true; zooming = true
    if (reduced.value) { commit(anchoredZoom(position.value, targetScale, x, width.value)); timer = setTimeout(finish, 180); return }
    let previous = performance.now()
    function tick(now: number) {
      const alpha = 1 - Math.exp(-Math.min(50, now - previous) / 65); previous = now
      const current = position.value.scale
      const scale = Math.abs(Math.log(targetScale / current)) < .0005 ? targetScale : Math.exp(Math.log(current) + Math.log(targetScale / current) * alpha)
      commit({ scale, center: anchor - (x - width.value / 2) / scale })
      if (scale !== targetScale) frame = requestAnimationFrame(tick)
      else { frame = 0; timer = setTimeout(finish, 160) }
    }
    frame = requestAnimationFrame(tick)
  }
  function down(e: PointerEvent) {
    if (!e.isPrimary || e.button !== 0) return
    cancel()
    pointer = { id: e.pointerId, x: e.clientX, y: e.clientY, last: e.clientX, time: performance.now(), velocity: 0, center: position.value.center, moved: false, element: e.currentTarget as HTMLElement }
  }
  function move(e: PointerEvent) {
    const p = pointer
    if (!p || p.id !== e.pointerId) return
    const dx = e.clientX - p.x, dy = e.clientY - p.y
    if (!p.moved) {
      if (Math.abs(dy) > Math.abs(dx) && Math.abs(dy) > 8) { pointer = undefined; return }
      if (Math.abs(dx) < 7) return
      p.moved = true; dragging.value = true; moving.value = true; p.element.setPointerCapture(p.id)
    }
    const now = performance.now()
    p.velocity = clamp(.4 * p.velocity - .6 * (e.clientX - p.last) / Math.max(1, now - p.time), -1.8, 1.8)
    p.last = e.clientX; p.time = now
    commit({ ...position.value, center: p.center - dx / position.value.scale })
  }
  function up(e: PointerEvent) {
    const p = pointer
    if (!p || p.id !== e.pointerId) return
    pointer = undefined; dragging.value = false
    if (p.element.hasPointerCapture(p.id)) p.element.releasePointerCapture(p.id)
    if (!p.moved) return
    suppressUntil = performance.now() + 400
    if (e.type !== 'pointerup' || reduced.value || performance.now() - p.time > 90) { finish(); return }
    let velocity = p.velocity, previous = performance.now(), travel = 0
    function coast(now: number) {
      const dt = Math.min(32, now - previous); previous = now
      const before = position.value.center
      commit({ ...position.value, center: before + velocity * dt / position.value.scale })
      travel += Math.abs(position.value.center - before) * position.value.scale
      velocity *= Math.exp(-dt / 100)
      if (Math.abs(velocity) > .04 && travel < 200 && before !== position.value.center) frame = requestAnimationFrame(coast)
      else { frame = 0; finish() }
    }
    frame = requestAnimationFrame(coast)
  }
  watch(reduced, () => { cancel(); finish() })
  watch(width, () => { cancel(); commit(position.value); finish() })
  onBeforeUnmount(cancel)
  return { position, dragging, moving, restore, cancel, fly, zoom, wheel, down, move, up,
    pan: (pixels: number) => fly({ ...position.value, center: position.value.center + pixels / position.value.scale }),
    suppressed: (e: MouseEvent) => e.detail !== 0 && performance.now() < suppressUntil }
}
