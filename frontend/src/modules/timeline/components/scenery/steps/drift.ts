import { canopyLayout } from './canopy'
import type { Season } from './wind'

interface Flake {
  x: number
  y: number
  age: number
  speed: number
  phase: number
  size: number
  vx: number
}

// 以分离后的枝条为坐标系，匹配五簇花叶。只从视口内的枝梢飘落。
const sprays = [[.08, .28], [.19, .18], [.31, .54], [.56, .34], [.88, .72]]

export class Drift {
  private petal = new Path2D('M-6 0 Q-3 -6 5 -3 L4 -1 L6 0 Q3 5 -6 0')
  private leaf = new Path2D('M-8 0 Q-3 -7 8 0 Q0 7 -8 0')
  private powder = new Path2D('M-1.7 0 a1.7 1.7 0 1 0 3.4 0 a1.7 1.7 0 1 0 -3.4 0')
  private flakes: Flake[] = []
  private credit = 1

  private release(width: number, height: number) {
    const branch = canopyLayout(width, height)
    const visible = sprays.filter(([x]) => branch.left + x * branch.width < width - 8)
    if (!visible.length) return
    const [x, y] = visible[Math.floor(Math.random() * visible.length)]
    const size = .55 + Math.random() * .68
    this.flakes.push({
      x: branch.left + x * branch.width + (Math.random() - .5) * 16,
      y: branch.top + y * branch.height, age: 0, phase: Math.random() * 6.28, size,
      speed: height * (.12 + size * .068), vx: 0,
    })
  }

  paint(
    ctx: CanvasRenderingContext2D, season: Season, month: number | undefined, night: boolean,
    width: number, height: number, time: number, dt: number, gust: number,
  ) {
    if (season === 'summer') {
      if (night) fireflies(ctx, width, height, time, gust)
      return
    }
    const frost = season === 'winter'
    const autumn = season === 'autumn'
    const strength = Math.abs(gust)
    const calm = frost ? 0 : (month === 3 || month === 9 ? .38 : .95)
    this.credit += dt * (calm + strength * (frost ? 16 : 9)) * (width < 600 ? .65 : 1)
    if (this.credit >= 1) {
      this.credit %= 1
      if (this.flakes.length < 19 && (!frost || strength > .28)) this.release(width, height)
    }
    const shape = frost ? this.powder : autumn ? this.leaf : this.petal
    for (let i = this.flakes.length - 1; i >= 0; i--) {
      const p = this.flakes[i]
      p.age += dt
      const phase = p.age * 2.6 + p.phase
      const breeze = -34 + 39 * Math.sin(phase) + gust * Math.min(420, width * .58)
      p.vx += (breeze - p.vx) * (1 - Math.exp(-dt * 5))
      p.x += p.vx * dt
      p.y += p.speed * dt * (1 + .25 * Math.cos(phase)) * (frost ? 1.45 : 1)
      const progress = p.y / height
      const end = frost ? .42 : .96
      if (progress > end || p.x < -16 || p.x > width + 16) {
        this.flakes.splice(i, 1)
        continue
      }
      // 穿过文字与缩略图时减弱，保留倾斜翻面和停风后的惯性。
      const fade = Math.min(1, p.age * 5, (end - progress) * 9)
      ctx.save()
      ctx.globalAlpha = fade * (.82 - .55 * Math.exp(-(((progress - .54) / .22) ** 2)))
      ctx.translate(p.x, p.y)
      ctx.rotate(phase * .65 + Math.sin(phase))
      ctx.scale(p.size, p.size * (.24 + .76 * Math.abs(Math.cos(phase * 1.4))))
      ctx.fillStyle = frost ? '#ffffff' : autumn ? (night ? '#ffbd69' : '#bd501f') : (night ? '#ffc9da' : '#da7088')
      ctx.fill(shape)
      ctx.restore()
    }
  }
}

function fireflies(ctx: CanvasRenderingContext2D, width: number, height: number, time: number, gust: number) {
  ctx.save()
  ctx.shadowBlur = 9
  ctx.shadowColor = '#ffe391'
  ctx.fillStyle = '#fff4ad'
  for (let i = 0; i < (width < 600 ? 5 : 12); i++) {
    const phase = i * 4.13 + time * .9
    ctx.globalAlpha = .42 + .38 * Math.sin(phase * 1.6)
    ctx.beginPath()
    ctx.arc(width * ((i * .381 + .13) % 1) + 12 * Math.cos(phase) + gust * 8,
      height * (.83 + .09 * Math.sin(phase * .74)), 1.6, 0, 2 * Math.PI)
    ctx.fill()
  }
  ctx.restore()
}
