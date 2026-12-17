// 体积遵循绝对张数，左右页与合上时的书口共用标尺，与页码百分比无关。
export function paperDepth(pages: number) {
  return 20 * (1 - Math.exp(-Math.log1p(Math.max(0, pages) / 12) * .38))
}

const stops = [
  [1, 1, 700], [7, 7, 1300], [15, 15, 1800], [30, 22, 2200],
  [100, 35, 2700], [500, 55, 3250], [1000, 70, 3650], [3000, 90, 4200],
]

export function turnPlan(delta: number) {
  const distance = Math.abs(delta)
  if (!Number.isSafeInteger(distance) || !distance) return { count: 0, duration: 0, forward: true }
  const k = stops.findIndex(([d]) => d >= distance)
  const end = stops[k < 0 ? stops.length - 1 : k]
  const start = k > 0 ? stops[k - 1] : end
  const t = k > 0 ? (distance - start[0]) / (end[0] - start[0]) : 1
  const value = (col: number) => Math.round(start[col] + (end[col] - start[col]) * t)
  return { count: value(1), duration: value(2), forward: delta > 0 }
}

// 首尾展示清晰的单页，中间用最多九张纸表现加速的纸扇。
export function activeSheets(t: number, count: number) {
  if (count <= 0 || t < 0 || t >= 1) return []
  const phased = t * .26 + .74 * t * t * (3 - 2 * t)
  const span = Math.min(9, 1 + (count - 1) * .24)
  const cursor = phased * (count - 1 + span)
  const angles = []
  for (let i = Math.max(0, Math.ceil(cursor - span)); i < count && i <= cursor; i++) {
    const u = (cursor - i) / span
    angles.push({ phase: u * (.64 + u * (1.08 - .72 * u)), index: i })
  }
  return angles
}
