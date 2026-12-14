export interface Point { x: number; y: number }
export interface PenPose extends Point { angle: number; length: number; lift: number; opacity: number }
export interface Sheet { width: number; height: number }

export const landingMs = 480
export const strokeMs = 2190
export const washMs = 2830

export function ease(t: number) {
  const u = Math.max(0, Math.min(1, t))
  return u * u * (3 - 2 * u)
}

function penLength({ width, height }: Sheet) {
  return Math.min(248, width * (width / height < 1.3 ? .40 : .32), height * .42)
}

export function restingPen(sheet: Sheet): PenPose {
  const length = penLength(sheet)
  return {
    x: sheet.width * .94 - length, y: sheet.height * .928,
    length, angle: -9, lift: 0, opacity: 1,
  }
}

export function raisedPen(sheet: Sheet): PenPose {
  const length = penLength(sheet)
  return {
    x: sheet.width * .86 - length * .79, y: sheet.height * .54,
    length, angle: -40, lift: 1, opacity: 1,
  }
}

function writingPen(sheet: Sheet, point: Point, angle: number, lift = 0): PenPose {
  const length = penLength(sheet)
  // 靠近上沿时稍微放平笔杆，保持钢笔尺寸恒定。
  const tilt = -Math.asin(Math.max(0, Math.min(1, (point.y - 10) / length))) * 180 / Math.PI
  const room = Math.max(0, sheet.width - point.x - 10)
  const upright = -Math.acos(Math.min(1, room / length)) * 180 / Math.PI
  return { ...point, angle: Math.min(upright, Math.max(angle, tilt)), length, lift, opacity: 1 }
}

export function lowerPen(sheet: Sheet, node: Point, progress: number): PenPose {
  const start = raisedPen(sheet)
  const end = writingPen(sheet, node, -49)
  const t = ease(progress)
  return {
    x: start.x + (end.x - start.x) * t,
    y: start.y + (end.y - start.y) * t - Math.sin(Math.PI * t) * sheet.height * .09,
    length: start.length + (end.length - start.length) * t,
    angle: start.angle + (end.angle - start.angle) * t,
    lift: 1 - t, opacity: 1,
  }
}

function cubic(a: number, b: number, c: number, d: number, t: number) {
  const s = 1 - t
  return s ** 3 * a + 3 * s * s * t * b + 3 * s * t * t * c + t ** 3 * d
}

// 前一段沿真实曲线落墨，接一笔回锋。靠近末端时改为向左起笔，短时间线也不画出界。
export function createStroke(
  sheet: Sheet, node: Point, start: number, end: number, routeY: (x: number) => number,
) {
  const { width, height } = sheet
  const right = Math.min(end, width * .82) - node.x
  const left = node.x - Math.max(start, width * .18)
  const sign = right < width * .1 && left > right ? -1 : 1
  const travel = Math.max(0, Math.min(width * .14, sign > 0 ? right : left))
  const turn = node.x + sign * travel
  const margin = width / height < 1.3 ? .076 : .022
  const across = (x: number) => width * (margin + (1 - 2 * margin) * (sign > 0 ? x : 1 - x))

  // 沿线起笔后，按上、中、下三道弧线折返。笔尖与纸面显影使用同一条轨迹。
  return (time: number): Point => {
    if (time <= .12) {
      const x = node.x + sign * travel * (time / .12) ** 1.6
      return { x, y: routeY(x) }
    }
    if (time < .26) {
      const t = (time - .12) / .14
      return {
        x: cubic(turn, turn + sign * width * .095, across(.96), across(.88), t),
        y: cubic(routeY(turn), routeY(turn), height * .31, height * .245, t),
      }
    }
    if (time < .5) {
      const t = (time - .26) / .24
      return {
        x: across(cubic(.88, .74, .06, .065, t)),
        y: height * cubic(.245, .13, .186, .38, t),
      }
    }
    if (time < .76) {
      const t = (time - .5) / .26
      return {
        x: across(cubic(.065, .07, .93, .935, t)),
        y: height * cubic(.38, .59, .43, .63, t),
      }
    }
    const t = Math.min(1, (time - .76) / .24)
    return {
      x: across(cubic(.935, .94, .35, .075, t)),
      y: height * cubic(.63, .815, .743, .865, t),
    }
  }
}

export function writePen(sheet: Sheet, stroke: (time: number) => Point, elapsed: number) {
  const t = Math.min(1, elapsed / strokeMs)
  const lift = ease((elapsed - strokeMs) / 340)
  const point = stroke(t)
  const pose = writingPen(sheet, {
    x: point.x + lift * sheet.width * .075,
    y: point.y - lift * sheet.height * .11,
  }, -49 - 8 * Math.sin(t * Math.PI) + 12 * lift, lift)
  pose.opacity = 1 - lift
  return pose
}
