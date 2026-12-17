import { starShape } from './components/opening/yearbookStar'
import { makePaperImpression } from '@/modules/timeline/components/opening/paperImpression'
import { dryField, dryMs, smooth, soakMs } from '@/modules/timeline/components/opening/starlightTiming'
import { activeSheets, turnPlan } from './turnGeometry'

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
export function landscape(view: HTMLElement) {
  const { clientWidth: width, clientHeight: height } = view
  const origin = starPosition(view)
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
  return { origin, paper: makePaperImpression(view, { width, height })?.surface, mask, alpha, pixels, delays }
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
  else { c.fillStyle = '#f7efde'; c.fillRect(0, 0, w, h) }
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

// 只画正在经过书脊的纸。以三次贝塞尔曲线弯起纸角，用前缘亮边/背面阴影表现叠放。
function sheet(c: CanvasRenderingContext2D, width: number, height: number, phase: number, dark: boolean) {
  const angle = phase * Math.PI
  const lift = Math.sin(angle), edge = width * Math.cos(angle)
  // 让书脊固定，翻起的自由边向上收成纸扇。横向和纵向同时弯曲，
  // 纸顶、纸脚都在裁剪框内，能看出每张纸而非平行的明暗条纹。
  const bow = width * .21 * lift
  const rise = height * .10 * lift
  const bend = width * .085 * lift
  const control = edge * .52 + bow
  const head = height * .1, foot = height * .985
  c.beginPath()
  c.moveTo(0, head)
  c.bezierCurveTo(edge * .18, head - rise * .82, control, head - rise * 1.36, edge, head - rise * .88)
  c.bezierCurveTo(edge - bend, height * .23, edge - bend * 1.1, height * .73, edge, foot - rise * .52)
  c.bezierCurveTo(control, foot - rise * .96, edge * .25, foot - rise * .85, 0, foot)
  c.closePath()
  const light = c.createLinearGradient(0, 0, edge || .01, 0)
  light.addColorStop(0, dark ? '#382e40' : '#bcae98')
  light.addColorStop(.13, dark ? '#615565' : '#e9dfcc')
  light.addColorStop(.6, dark ? '#877987' : '#fffbef')
  light.addColorStop(1, dark ? '#574859' : '#eaddc7')
  c.fillStyle = light
  c.shadowColor = '#20131c50'
  c.shadowBlur = 8 + lift * 12
  c.shadowOffsetX = lift * (edge < 0 ? -5 : 5)
  c.fill()
  c.shadowBlur = c.shadowOffsetX = 0
  c.lineWidth = 1.4
  c.strokeStyle = dark ? '#a297a5' : '#b29a72'
  c.stroke()
}

export function drawTurn(layer: Layer, plan: ReturnType<typeof turnPlan>, t: number, paper?: HTMLCanvasElement) {
  const { ctx: c, width: w, height: h } = layer
  const dark = document.documentElement.classList.contains('dark')
  const pages = activeSheets(t, plan.count).sort((a, b) => Math.abs(b.phase - .5) - Math.abs(a.phase - .5))
  c.clearRect(0, 0, w, h)
  c.save()
  const coverage = Math.min(1, (1 - t) * 5)
  c.globalAlpha = coverage
  if (paper) c.drawImage(paper, 0, 0, w, h)
  else {
    c.fillStyle = dark ? '#463d50' : '#f6eddc'
    c.fillRect(0, 0, w, h)
  }
  // 书口内静止的两叠纸，反衬前景翻动中的曲面和方向。
  const pile = Math.min(1, t * 7, (1 - t) * 7)
  c.globalAlpha = coverage * pile
  const fold = c.createLinearGradient(0, 0, w, 0)
  const sheetColor = dark ? '#54475c' : '#fff9e9'
  const spineColor = dark ? '#251e2b' : '#bba891'
  for (const p of [0, .43, .57, 1]) fold.addColorStop(p, sheetColor)
  fold.addColorStop(.5, spineColor)
  c.fillStyle = fold
  c.strokeStyle = dark ? '#958372' : '#c7b497'
  c.beginPath()
  c.roundRect(w * .006, h * .1, w * .988, h * .885, 9)
  c.fill()
  c.stroke()
  c.globalAlpha = coverage
  c.translate(w / 2, 0)
  c.scale(plan.forward ? 1 : -1, 1)
  for (const { phase } of pages) sheet(c, w * .494, h, phase, dark)
  c.restore()
}
