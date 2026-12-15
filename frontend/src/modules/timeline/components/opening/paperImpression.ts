import { clamp, grain, type PaperSize } from './starlightTiming'

export interface PaperImpression {
  surface: HTMLCanvasElement
  url: string
}

export function paperResolution(sheet: PaperSize) {
  const scale = Math.min(1, 1024 / Math.max(sheet.width, sheet.height),
    Math.sqrt(390000 / (sheet.width * sheet.height)))
  return { width: Math.max(1, Math.round(sheet.width * scale)), height: Math.max(1, Math.round(sheet.height * scale)) }
}

export function coverCrop(width: number, height: number, sourceWidth: number, sourceHeight: number, x: number, y: number) {
  const scale = Math.max(width / sourceWidth, height / sourceHeight)
  const w = sourceWidth * scale, h = sourceHeight * scale
  return { x: (width - w) * x, y: (height - h) * y, width: w, height: h }
}

function drawLayer(ctx: CanvasRenderingContext2D, origin: { x: number; y: number }, layer: HTMLCanvasElement | HTMLImageElement) {
  const box = layer.getBoundingClientRect()
  if (!box.width || !box.height) return
  const left = box.left - origin.x, top = box.top - origin.y
  if (layer instanceof HTMLCanvasElement) {
    if (layer.width && layer.height) ctx.drawImage(layer, left, top, box.width, box.height)
  } else if (layer.complete && layer.naturalWidth) {
    if (layer.dataset.paperLayer === 'cover') {
      const [x, y] = getComputedStyle(layer).objectPosition.split(' ').map(value => parseFloat(value) / 100)
      const crop = coverCrop(box.width, box.height, layer.naturalWidth, layer.naturalHeight, x, y)
      ctx.drawImage(layer, left + crop.x, top + crop.y, crop.width, crop.height)
    } else ctx.drawImage(layer, left, top, box.width, box.height)
  }
}

// 共用现有图层的位置与裁切，复用已载入的插画及补色、枝梢画布，不请求或截图用户照片。
export function makePaperImpression(viewport: HTMLElement, sheet: PaperSize): PaperImpression | undefined {
  const { width, height } = paperResolution(sheet)
  const surface = document.createElement('canvas')
  surface.width = width
  surface.height = height
  const ctx = surface.getContext('2d', { willReadFrequently: true })
  if (!ctx) return
  const image = ctx.createImageData(width, height)
  const layers = Array.from(viewport.querySelectorAll<HTMLCanvasElement | HTMLImageElement>('[data-paper-layer]'))
  const luminance = new Float32Array(width * height)
  let lo = 255, hi = 0
  if (layers.length) {
    ctx.scale(width / sheet.width, height / sheet.height)
    try {
      const frame = viewport.getBoundingClientRect()
      const origin = { x: frame.left + viewport.clientLeft, y: frame.top + viewport.clientTop }
      layers.forEach(layer => drawLayer(ctx, origin, layer))
      const pixels = ctx.getImageData(0, 0, width, height).data
      const histogram = new Uint32Array(256)
      for (let i = 0; i < luminance.length; i++) {
        const at = i * 4
        const value = Math.round(pixels[at] * .24 + pixels[at + 1] * .62 + pixels[at + 2] * .14)
        luminance[i] = value
        histogram[value]++
      }
      let samples = 0
      for (let i = 0; i < histogram.length; i++) {
        samples += histogram[i]
        if (samples > luminance.length * .03) { lo = i; break }
      }
      samples = 0
      for (let i = 255; i >= 0; i--) {
        samples += histogram[i]
        if (samples > luminance.length * .08) { hi = i; break }
      }
    } catch { /* 无法读取插画时仅保留纸张。 */ }
  }

  writePaperPixels(image, luminance, lo, hi)
  ctx.putImageData(image, 0, 0)
  return { surface, url: surface.toDataURL('image/jpeg', .92) }
}

export function writePaperPixels(image: ImageData, luminance: Float32Array, lo: number, hi: number) {
  const { width, height } = image
  // 夜景的明暗跨度小，需加强线稿。日景保留水彩层次，避免草叶变成密集的黑点。
  const range = Math.max(30, hi - lo)
  const lineGain = .68 + 1.02 * clamp((105 - range) / 75)
  for (let y = 0; y < height; y++) {
    const above = y > 0 ? width : 0
    const below = y < height - 1 ? width : 0
    for (let x = 0; x < width; x++) {
      const i = y * width + x
      const luma = luminance[i]
      const left = luminance[x > 0 ? i - 1 : i]
      const right = luminance[x < width - 1 ? i + 1 : i]
      const top = luminance[i - above]
      const bottom = luminance[i + below]
      // 对称采样勾出山脊和石阶，补回两侧同亮的细枝。先算墨色再叠纸纹。
      const slope = Math.abs(left - right) + Math.abs(top - bottom)
      const detail = Math.max(0, (left + right + top + bottom) * .25 - luma)
      const edge = Math.min(34, Math.max(0, slope + detail - 2) * lineGain)
      const wash = clamp((hi - luma) / range)
      const ink = hi > lo ? 36 * wash + edge : 0
      const texture = grain(x, y) * 12 + grain(x >> 3, y >> 1) * 4 + Math.cos(x / width * Math.PI * 4) * 2.2
      image.data[i * 4] = 250 + texture - ink
      image.data[i * 4 + 1] = 244 + texture - ink * 1.04
      image.data[i * 4 + 2] = 229 + texture - ink * .92
      image.data[i * 4 + 3] = 255
    }
  }
}
