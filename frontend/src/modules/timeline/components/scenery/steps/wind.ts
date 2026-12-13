import { clamp, type CameraPosition } from '../../../utils/journeyTime'

export type Season = 'spring' | 'summer' | 'autumn' | 'winter'

// 年份没有代表月份，保持封面春景，避免横跨多年时反复换景。
export function seasonForMonth(month?: number): Season {
  if (month === undefined) return 'spring'
  if (month < 3 || month >= 12) return 'winter'
  if (month < 6) return 'spring'
  if (month < 9) return 'summer'
  return 'autumn'
}

// 用屏幕位移而非天数计算阵风。缩放时中心日期随锚点移动，不视作横向风。
export function travel(previous: CameraPosition, next: CameraPosition) {
  if (next.scale !== previous.scale) return 0
  return clamp((previous.center - next.center) * next.scale, -200, 200)
}

export class HillsideWind {
  gust = 0
  sway = 0
  private velocity = 0

  advance(distance: number, seconds: number, time: number) {
    // 距离给风一个冲量，停止拖动后自然衰减。枝梢的惯性略慢于草叶。
    this.gust = clamp(this.gust * Math.exp(-seconds * 2.5) + distance / 170, -1, 1)
    const breeze = .17 * Math.sin(time * 1.65) + .09 * Math.sin(time * 3.3 + .7)
    const target = this.gust + breeze
    this.velocity += (70 * (target - this.sway) - 10 * this.velocity) * seconds
    this.sway += this.velocity * seconds
  }
}
