import type { CameraPosition } from '../../../utils/journeyTime'
import { Drift } from './drift'
import { paintGrass } from './meadow'
import { HillsideWind, travel, type Season } from './wind'

interface View {
  position?: CameraPosition
  season: Season
  month?: number
  night: boolean
}

export function animateHillside(
  canvas: HTMLCanvasElement, stage: HTMLElement,
  { width, height }: { width: number; height: number }, current: () => View,
) {
  const ctx = canvas.getContext('2d')
  if (!ctx || typeof Path2D === 'undefined') return () => {}
  const wind = new HillsideWind()
  let drift = new Drift()
  let previous = current()
  let frame = 0
  let last = 0
  let time = 0

  const ratio = Math.min(window.devicePixelRatio, 1.5)
  canvas.width = Math.round(width * ratio)
  canvas.height = Math.round(height * ratio)
  ctx.setTransform(ratio, 0, 0, ratio, 0, 0)

  function draw(now: number) {
    frame = requestAnimationFrame(draw)
    if (!width || !height || now - last < 32 || !ctx) return
    const dt = Math.min(.05, (now - last) / 1000)
    last = now
    time += dt
    const view = current()
    const distance = previous.position && view.position ? travel(previous.position, view.position) : 0
    if (view.season !== previous.season) drift = new Drift()
    previous = view
    wind.advance(distance, dt, time)
    const angle = wind.sway * (view.season === 'winter' ? .46 : .92)
    stage.style.setProperty('--sway', angle.toFixed(3) + 'deg')
    ctx.clearRect(0, 0, width, height)
    paintGrass(ctx, view.season, view.night, width, height, time, wind.gust)
    drift.paint(ctx, view.season, view.month, view.night, width, height, time, dt, wind.gust)
  }

  function updateVisibility() {
    cancelAnimationFrame(frame)
    if (!document.hidden) {
      previous = current()
      last = performance.now()
      frame = requestAnimationFrame(draw)
    }
  }
  document.addEventListener('visibilitychange', updateVisibility)
  updateVisibility()
  return () => {
    document.removeEventListener('visibilitychange', updateVisibility)
    cancelAnimationFrame(frame)
    stage.style.removeProperty('--sway')
  }
}
