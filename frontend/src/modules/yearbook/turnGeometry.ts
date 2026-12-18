// 体积遵循绝对张数，左右页与合上时的书口共用标尺，与页码百分比无关。
export function paperDepth(pages: number) {
  return 20 * (1 - Math.exp(-Math.log1p(Math.max(0, pages) / 12) * .38))
}

// 距离只影响书口厚度和过脊的节奏，整叠纸始终只翻一次。
export function turnPlan(delta: number, passage: 'page' | 'journey' | 'discovery' = 'page') {
  const count = Math.abs(delta)
  if (!Number.isSafeInteger(count) || !count) return { count: 0, duration: 0, forward: true }
  const duration = passage === 'discovery' ? 680 : passage === 'journey' ? 510
    : Math.round(410 + Math.min(310, 64 * Math.log(count)))
  return { count, duration, forward: delta > 0 }
}

export function turnAngle(progress: number) {
  const t = Math.max(0, Math.min(1, progress))
  return 180 * t * t * (3 - 2 * t)
}
