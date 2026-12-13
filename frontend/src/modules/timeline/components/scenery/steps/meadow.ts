import type { Season } from './wind'

// 使用固定种子散布草叶。位置与原画中的草坡对齐，调整窗口后仍在原处。
function scatterBlades() {
  let seed = 137
  function random() {
    seed = (seed * 16807) % 2147483647
    return seed / 2147483647
  }
  return Array.from({ length: 216 }, () => {
    const x = .25 + random() * .75
    return {
      x,
      y: .933 + random() * .069 - .23 * Math.max(0, x - .78),
      height: .045 + random() * .064,
      slope: random() * .7 - .16,
      phase: random() * Math.PI,
      seedHead: random() < .15,
    }
  })
}

const blades = scatterBlades()
const colors = {
  spring: ['#627338', '#c3bd85'],
  summer: ['#4b6423', '#b3c968'],
  autumn: ['#a66c33', '#efb46b'],
  winter: ['#957b69', '#d7bf9f'],
}

export function paintGrass(
  ctx: CanvasRenderingContext2D, season: Season, night: boolean,
  width: number, height: number, time: number, gust: number,
) {
  const span = Math.max(width * 1.02, height * 1.94)
  const winter = season === 'winter'
  ctx.fillStyle = colors[season][night ? 1 : 0]
  for (const blade of blades) {
    if (winter && !blade.seedHead) continue
    const x = (blade.x - .38) * span + .38 * width
    if (x < -60 || x > width + 60) continue
    const y = blade.y * height
    const wave = Math.sin(time * 2.4 - blade.x * 18) + .52 * Math.cos(time * 4 + blade.phase)
    const lean = blade.slope + .16 * wave + gust * .74
    const length = blade.height * height
    const dy = -length / Math.sqrt(1 + lean * lean)
    const dx = -dy * lean
    ctx.globalAlpha = (night ? .23 : .34) * (.65 + blade.phase * .18)
    ctx.beginPath()
    ctx.moveTo(x, y)
    ctx.quadraticCurveTo(x + dx * .16, y + dy * .73, x + dx, y + dy)
    ctx.quadraticCurveTo(x + dx * .16 + 1.8, y + dy * .73, x, y)
    ctx.fill()
    if (blade.seedHead) {
      ctx.beginPath()
      ctx.ellipse(x + dx, y + dy, 1.35, length * .09, Math.atan2(dx, -dy * .35), 0, 2 * Math.PI)
      ctx.fill()
    }
  }
}
