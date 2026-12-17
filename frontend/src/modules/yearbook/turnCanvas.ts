import { starShape } from './components/opening/yearbookStar'
import { makePaperImpression } from '@/modules/timeline/components/opening/paperImpression'
import { dryField, dryMs, smooth, soakMs } from '@/modules/timeline/components/opening/starlightTiming'

export interface InkPoint { x: number; y: number }
export function starPosition(view: HTMLElement, selector = '.journey-node.selected .node-dot') {
  const mark = view.querySelector(selector)?.getBoundingClientRect()
  const rect = view.getBoundingClientRect()
  if (!mark?.width || !rect.width || !rect.height) return
  return { x: (mark.left + mark.width / 2 - rect.left) / rect.width,
    y: (mark.top + mark.height / 2 - rect.top) / rect.height }
}

const gleam = new Path2D(starShape)
export function drawStar(c: CanvasRenderingContext2D, x: number, y: number, size: number) {
  c.save()
  c.translate(x, y)
  c.scale(size / 13, size / 13)
  c.shadowColor = '#ffb435'
  c.shadowBlur = 14
  c.strokeStyle = '#e1a44f'
  c.fillStyle = '#fff3b8'
  c.lineWidth = 1.3
  c.stroke(gleam)
  c.fill(gleam)
  c.restore()
}

// 只从标记过的风景图层取纸面；不复制当前记录、照片或彩色层上的控件。
export function landscape(view: HTMLElement, date?: string) {
  const { clientWidth: width, clientHeight: height } = view
  const target = date && starPosition(view, '[data-time="' + CSS.escape(date) + '"] .node-dot')
  const origin = target && target.x >= 0 && target.x <= 1 ? target : starPosition(view)
  if (!origin || !width || !height) return
  const route = view.querySelector<SVGPathElement>('.route-line')
  const span = route?.getTotalLength() ?? 0
  const ridge = route && span ? Array.from({ length: 65 }, (_, i) => route.getPointAtLength(span * i / 64)) : []
  const delay = dryField({ width, height }, { x: origin.x * width, y: origin.y * height }, x => {
    if (!ridge.length) return origin.y * height
    return ridge.reduce((closest, point) => Math.abs(point.x - x) < Math.abs(closest.x - x) ? point : closest).y
  })
  const mask = document.createElement('canvas')
  const scale = Math.min(1, 240 / Math.max(width, height))
  mask.width = Math.max(1, Math.round(width * scale))
  mask.height = Math.max(1, Math.round(height * scale))
  const alpha = mask.getContext('2d')
  const pixels = alpha?.createImageData(mask.width, mask.height)
  const delays = new Uint16Array(mask.width * mask.height)
  delays.forEach((_, i) => {
    delays[i] = delay(i % mask.width * width / mask.width, Math.floor(i / mask.width) * height / mask.height)
  })
  const stock = getComputedStyle(view).getPropertyValue('--surface').trim()
  const paper = makePaperImpression(view, { width, height }, stock)?.surface
  return { origin, paper, mask, alpha, pixels, delays }
}

export function prepareCanvas(view: HTMLElement) {
  const canvas = document.createElement('canvas')
  const box = view.getBoundingClientRect()
  const width = box.width
  const top = Math.max(0, box.top)
  const height = Math.max(0, Math.min(box.bottom, window.innerHeight) - top)
  if (!width || !height) return
  const scale = Math.min(1.5, window.devicePixelRatio || 1, 1800 / Math.max(width, height))
  canvas.width = Math.max(1, Math.round(width * scale))
  canvas.height = Math.max(1, Math.round(height * scale))
  const ctx = canvas.getContext('2d')
  if (!ctx) return
  canvas.className = 'book-passage'
  canvas.setAttribute('aria-hidden', 'true')
  Object.assign(canvas.style, {
    position: 'fixed', pointerEvents: 'none', zIndex: '60', top: top + 'px', left: box.left + 'px',
    width: width + 'px', height: height + 'px', borderRadius: getComputedStyle(view).borderRadius,
  })
  ctx.scale(canvas.width / width, canvas.height / height)
  document.body.append(canvas)
  return { canvas, ctx, width, height }
}

type Layer = NonNullable<ReturnType<typeof prepareCanvas>>
type Landscape = NonNullable<ReturnType<typeof landscape>>

export function wash({ ctx: c, width: w, height: h }: Layer, scene: Landscape, t: number, star = true) {
  const x = scene.origin.x * w, y = scene.origin.y * h
  c.clearRect(0, 0, w, h)
  c.save()
  const { alpha, mask, pixels, delays } = scene
  if (t < 1 && (!alpha || !pixels)) c.globalAlpha = smooth(t)
  if (scene.paper) c.drawImage(scene.paper, 0, 0, w, h)
  else { c.fillStyle = getComputedStyle(c.canvas).getPropertyValue('--surface'); c.fillRect(0, 0, w, h) }
  if (t < 1 && alpha && pixels) {
    for (let i = 0; i < delays.length; i++) {
      pixels.data[i * 4 + 3] = 255 * smooth((t * dryMs - delays[i]) / soakMs)
    }
    alpha.putImageData(pixels, 0, 0)
    c.globalCompositeOperation = 'destination-in'
    c.drawImage(mask, 0, 0, w, h)
  }
  c.restore()
  if (star) drawStar(c, x, y, 7 + Math.sin(Math.PI * t) * 3)
}
