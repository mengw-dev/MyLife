import { ease, landingMs, strokeMs, washMs, type Point, type Sheet } from '@/modules/yearbook/components/opening/penMotion'

// 固定纸纤维，不在每一帧重新抽样。不同尺度的噪声叠加形成干湿不匀的水彩边缘。
function grain(x: number, y: number) {
  let n = Math.imul(x, 374761393) + Math.imul(y, 668265263)
  n = Math.imul(n ^ (n >>> 13), 1274126177)
  return ((n ^ (n >>> 16)) >>> 0) / 4294967296 - .5
}

function noise(x: number, y: number) {
  const i = Math.floor(x), j = Math.floor(y)
  const u = ease(x - i), v = ease(y - j)
  return (grain(i, j) * (1 - u) + grain(i + 1, j) * u) * (1 - v)
    + (grain(i, j + 1) * (1 - u) + grain(i + 1, j + 1) * u) * v
}

// 先沿笔迹采样落笔时刻，再求各处最早被墨水浸润的时间。首笔不能抢在回锋前铺满整幅画。
export function createInkTiming(sheet: Sheet, stroke: (t: number) => Point, hillside: boolean) {
  const aspect = Math.max(.7, Math.min(2.3, sheet.width / sheet.height))
  const horizontal = aspect * 1.5
  const count = 80
  const segments = Array.from({ length: count }, (_, i) => {
    const a = stroke(i / count)
    const b = stroke((i + 1) / count)
    const dx = (b.x - a.x) / sheet.width * horizontal
    const dy = (b.y - a.y) / sheet.height
    return {
      x: a.x / sheet.width * horizontal, y: a.y / sheet.height,
      dx, dy, lengthSquared: dx * dx + dy * dy, at: i * strokeMs / count,
      reach: .022 + .156 * ease((i / count - .16) / .15),
    }
  })
  return (x: number, y: number) => {
    let arrival = Infinity
    for (const segment of segments) {
      if (segment.at >= arrival) break
      const dx = x * horizontal - segment.x, dy = y - segment.y
      // 投影到连续笔迹上。仅向各采样点洇开会在横向快划时留下串珠状边缘。
      const t = segment.lengthSquared
        ? Math.min(1, Math.max(0, (dx * segment.dx + dy * segment.dy) / segment.lengthSquared))
        : 0
      const distance = Math.sqrt((dx - t * segment.dx) ** 2 + (dy - t * segment.dy) ** 2)
      const beyond = Math.max(0, distance - segment.reach)
      const contact = segment.at + t * strokeMs / count
      arrival = Math.min(arrival, contact + distance * 1360 + beyond * beyond * 94000)
    }
    // 石阶与近草比山谷稍晚显现。纸张边缘的余墨在收笔后自然汇合。
    const foreground = hillside ? 100 * ease((y - .67) / .33) : 0
    const edge = 155 * noise(x * 8, y * 6) + 88 * noise(x * 22, y * 17)
      + 51 * noise(x * 56, y * 41) + 30 * noise(x * 145, y * 110)
    const delay = Math.max(0, arrival - strokeMs)
    const at = Math.min(arrival, strokeMs) + 340 * delay / (delay + 420)
    return at + foreground + edge * ease(at / 300) * .72
  }
}

export function paintWash(
  canvas: HTMLCanvasElement, sheet: Sheet, timing: (x: number, y: number) => number,
  stroke: (time: number) => Point,
) {
  const ctx = canvas.getContext('2d')
  if (!ctx) return null
  // 只画遮住场景的纸层，文字、照片与 SVG 路径保持原分辨率。
  const ratio = Math.min(1, 460 / Math.max(sheet.width, sheet.height), Math.sqrt(96000 / (sheet.width * sheet.height)))
  const width = canvas.width = Math.ceil(sheet.width * ratio)
  const height = canvas.height = Math.ceil(sheet.height * ratio)
  const arrival = new Uint16Array(width * height)
  const image = ctx.createImageData(width, height)
  const pixels = image.data
  // 落笔前按帧预计算各行，避免一次遍历整幅纸的笔迹距离阻塞钢笔起落。
  let row = 0
  return (elapsed: number) => {
    const limit = Math.min(height, Math.ceil(height * (1 + elapsed / landingMs)))
    for (; row < limit; row++) {
      for (let x = 0; x < width; x++) {
        const i = row * width + x
        arrival[i] = Math.min(washMs - 170, timing(x / width, row / height))
        const tone = 5 * Math.cos(2 * Math.PI * (x / width - .12)) + grain(x, row) * 6
        pixels[i * 4] = 248 + tone
        pixels[i * 4 + 1] = 240 + tone
        pixels[i * 4 + 2] = 222 + tone
      }
    }
    if (elapsed < 0) return

    for (let i = 0; i < arrival.length; i++) {
      const wet = (elapsed - arrival[i]) / 170
      pixels[i * 4 + 3] = 255 * (1 - ease(wet))
    }
    ctx.putImageData(image, 0, 0)

    // 从笔尖到湿墨之间始终留一段连续的金线。即使浏览器跳帧也按笔迹补齐。
    const tail = Math.max(0, elapsed - 275)
    const tip = Math.min(elapsed, strokeMs)
    if (tail >= tip) return
    ctx.save()
    ctx.scale(width / sheet.width, height / sheet.height)
    ctx.lineCap = 'round'
    let last = stroke(tail / strokeMs)
    for (let time = tail; time < tip; time += 10) {
      const next = stroke(Math.min(time + 10, tip) / strokeMs)
      const pressure = 1 - (elapsed - time) / 275
      ctx.beginPath()
      ctx.moveTo(last.x, last.y)
      ctx.lineTo(next.x, next.y)
      ctx.globalCompositeOperation = 'destination-out'
      ctx.lineWidth = 4 + 18 * (1 - pressure)
      ctx.strokeStyle = 'rgba(0,0,0,.68)'
      ctx.stroke()
      ctx.globalCompositeOperation = 'source-over'
      ctx.lineWidth = 3
      ctx.strokeStyle = `rgba(255,207,112,${pressure})`
      ctx.stroke()
      last = next
    }
    ctx.restore()
  }
}
