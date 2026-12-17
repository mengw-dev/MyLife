import { onBeforeUnmount, ref, watch, type Ref } from 'vue'
import { anchoredZoom, clamp, constrain, interactiveScale, timeAt, type CameraPosition, type JourneyRange } from '../utils/journeyTime'

interface PointerDrag {
  id: number
  startX: number
  startY: number
  lastX: number
  lastTime: number
  velocity: number
  startCenter: number
  moved: boolean
  element: HTMLElement
}

export function useJourneyCamera(
  width: Ref<number>,
  reduced: Ref<boolean>,
  range: Ref<JourneyRange>,
  onSettled: (position: CameraPosition) => void,
) {
  const position = ref<CameraPosition>({ center: 0, scale: .65 })
  const dragging = ref(false)
  const moving = ref(false)
  let frame = 0
  let settleTimer: ReturnType<typeof setTimeout> | undefined
  let suppressClickAfterDrag = false
  let targetScale = .65
  let zooming = false
  let pointer: PointerDrag | undefined

  function setCameraPosition(value: CameraPosition) {
    position.value = constrain(value, width.value, range.value)
  }

  function notifyCameraSettled() {
    moving.value = false
    zooming = false
    onSettled({ ...position.value })
  }

  function stopCameraAnimation() {
    cancelAnimationFrame(frame)
    frame = 0
    clearTimeout(settleTimer)
    moving.value = false
    zooming = false
    targetScale = position.value.scale
  }

  function releasePointer() {
    const drag = pointer
    pointer = undefined
    dragging.value = false
    if (!drag) return
    window.removeEventListener('pointerup', handlePointerEnd)
    window.removeEventListener('pointercancel', handlePointerEnd)
    window.removeEventListener('blur', interruptDrag)
    if (drag?.element.hasPointerCapture(drag.id)) {
      drag.element.releasePointerCapture(drag.id)
    }
  }

  function interruptDrag() {
    const moved = pointer?.moved
    releasePointer()
    if (moved) notifyCameraSettled()
  }

  function cancelCameraInteraction() {
    stopCameraAnimation()
    releasePointer()
  }

  function restoreCameraPosition(value: CameraPosition) {
    cancelCameraInteraction()
    setCameraPosition(value)
    targetScale = position.value.scale
  }

  function animateCameraTo(value: CameraPosition, animate = true) {
    cancelCameraInteraction()
    const from = { ...position.value }
    const to = constrain(value, width.value, range.value)
    if (reduced.value || !animate) {
      setCameraPosition(to)
      notifyCameraSettled()
      return
    }
    moving.value = true
    const startedAt = performance.now()

    function advanceTransitionFrame(now: number) {
      const progress = Math.min(1, (now - startedAt) / 380)
      const easedProgress = 1 - (1 - progress) ** 3
      setCameraPosition({
        center: from.center + (to.center - from.center) * easedProgress,
        scale: Math.exp(Math.log(from.scale) + Math.log(to.scale / from.scale) * easedProgress),
      })
      if (progress < 1) {
        frame = requestAnimationFrame(advanceTransitionFrame)
        return
      }
      frame = 0
      targetScale = to.scale
      notifyCameraSettled()
    }
    frame = requestAnimationFrame(advanceTransitionFrame)
  }

  function zoomByFactor(factor: number, x = width.value / 2) {
    const scale = interactiveScale(position.value.scale, factor, width.value)
    const next = anchoredZoom(position.value, scale, x, width.value, range.value)
    animateCameraTo(next)
  }

  function handleWheel(e: WheelEvent) {
    if (e.ctrlKey || e.metaKey || pointer || (e.target as Element).closest('input,select,textarea,[data-no-camera]')) return
    if (!e.cancelable) return
    e.preventDefault()
    const element = e.currentTarget as HTMLElement
    if (Math.abs(e.deltaX) > Math.abs(e.deltaY)) {
      stopCameraAnimation()
      moving.value = true
      const dayShift = clamp(e.deltaX, -200, 200) / position.value.scale
      setCameraPosition({ ...position.value, center: position.value.center + dayShift })
      settleTimer = setTimeout(notifyCameraSettled, 180)
      return
    }
    const unit = e.deltaMode === 1 ? 16 : e.deltaMode === 2 ? element.clientHeight : 1
    const delta = clamp(e.deltaY * unit, -240, 240)
    const x = e.clientX - element.getBoundingClientRect().left
    const anchor = timeAt(x, position.value, width.value)
    // 连续滚动更新同一个缩放目标，并维持指针下的日期。
    const baseScale = zooming ? targetScale : position.value.scale
    targetScale = interactiveScale(baseScale, Math.exp(-delta * .0035), width.value)
    cancelAnimationFrame(frame)
    clearTimeout(settleTimer)
    moving.value = true
    zooming = true
    if (reduced.value) {
      setCameraPosition(anchoredZoom(position.value, targetScale, x, width.value, range.value))
      settleTimer = setTimeout(notifyCameraSettled, 180)
      return
    }
    let previousTime = performance.now()

    function advanceZoomFrame(now: number) {
      const progress = 1 - Math.exp(-Math.min(50, now - previousTime) / 65)
      previousTime = now
      const currentScale = position.value.scale
      const logScaleRatio = Math.log(targetScale / currentScale)
      const scale = Math.abs(logScaleRatio) < .0005
        ? targetScale
        : Math.exp(Math.log(currentScale) + logScaleRatio * progress)
      setCameraPosition({ scale, center: anchor - (x - width.value / 2) / scale })
      if (scale !== targetScale) {
        frame = requestAnimationFrame(advanceZoomFrame)
        return
      }
      frame = 0
      settleTimer = setTimeout(notifyCameraSettled, 160)
    }
    frame = requestAnimationFrame(advanceZoomFrame)
  }

  function handlePointerDown(e: PointerEvent) {
    if (!e.isPrimary || e.button !== 0) return
    cancelCameraInteraction()
    suppressClickAfterDrag = false
    pointer = {
      id: e.pointerId,
      startX: e.clientX,
      startY: e.clientY,
      lastX: e.clientX,
      lastTime: performance.now(),
      velocity: 0,
      startCenter: position.value.center,
      moved: false,
      element: e.currentTarget as HTMLElement,
    }
    // 达到拖动阈值之前不能捕获指针，否则会吞掉子按钮的点击。
    window.addEventListener('pointerup', handlePointerEnd)
    window.addEventListener('pointercancel', handlePointerEnd)
    window.addEventListener('blur', interruptDrag)
  }

  function handlePointerMove(e: PointerEvent) {
    const drag = pointer
    if (!drag || drag.id !== e.pointerId) return
    if (e.buttons === 0) return interruptDrag()
    const dx = e.clientX - drag.startX
    const dy = e.clientY - drag.startY
    if (!drag.moved) {
      if (Math.abs(dy) > Math.abs(dx) && Math.abs(dy) > 8) {
        releasePointer()
        return
      }
      if (Math.abs(dx) < 7) return
      drag.moved = true
      dragging.value = true
      moving.value = true
      drag.element.setPointerCapture(drag.id)
    }
    const now = performance.now()
    const pointerSpeed = (e.clientX - drag.lastX) / Math.max(1, now - drag.lastTime)
    drag.velocity = clamp(.4 * drag.velocity - .6 * pointerSpeed, -1.8, 1.8)
    drag.lastX = e.clientX
    drag.lastTime = now
    setCameraPosition({ ...position.value, center: drag.startCenter - dx / position.value.scale })
  }

  function handlePointerEnd(e: PointerEvent) {
    const drag = pointer
    if (!drag || drag.id !== e.pointerId) return
    releasePointer()
    if (!drag.moved) return
    // 只吞掉拖动自身合成的那次 click；下一次 pointerdown 会清除标记，拖完立刻点选不受影响。
    suppressClickAfterDrag = true
    if (e.type !== 'pointerup' || reduced.value || performance.now() - drag.lastTime > 90) {
      notifyCameraSettled()
      return
    }
    let velocity = drag.velocity
    let previousTime = performance.now()
    let travel = 0

    function advanceInertiaFrame(now: number) {
      const elapsed = Math.min(32, now - previousTime)
      previousTime = now
      const previousCenter = position.value.center
      setCameraPosition({ ...position.value, center: previousCenter + velocity * elapsed / position.value.scale })
      travel += Math.abs(position.value.center - previousCenter) * position.value.scale
      velocity *= Math.exp(-elapsed / 100)
      if (Math.abs(velocity) > .04 && travel < 200 && previousCenter !== position.value.center) {
        frame = requestAnimationFrame(advanceInertiaFrame)
        return
      }
      frame = 0
      notifyCameraSettled()
    }
    frame = requestAnimationFrame(advanceInertiaFrame)
  }

  watch(reduced, () => {
    cancelCameraInteraction()
    notifyCameraSettled()
  })
  watch([width, range], ([size, bounds], [previous]) => {
    // 主动定位先拓宽范围，不应中断同一帧发起的镜头移动。
    const next = constrain(position.value, size, bounds)
    if (size === previous && (moving.value || (next.center === position.value.center && next.scale === position.value.scale))) return
    cancelCameraInteraction()
    setCameraPosition(position.value)
    notifyCameraSettled()
  })

  onBeforeUnmount(cancelCameraInteraction)
  return {
    position, dragging, moving, restoreCameraPosition, cancelCameraInteraction, animateCameraTo,
    zoomByFactor, handleWheel, handlePointerDown, handlePointerMove, handlePointerEnd,
    panByPixels: (pixels: number) => animateCameraTo({ ...position.value, center: position.value.center + pixels / position.value.scale }),
    shouldSuppressClick: (e: MouseEvent) => {
      if (e.detail === 0 || !suppressClickAfterDrag) return false
      suppressClickAfterDrag = false
      return true
    },
  }
}
