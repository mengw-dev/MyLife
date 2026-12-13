// 每个月只改变岸边景物的丰疏。霜雪指山脊、树梢的积雪，不代表当天降水。
export interface LakeMonth {
  buds?: number
  flowers?: number
  willow?: number
  maple?: number
  fullCanopy?: boolean
  frost?: number
  fireflies?: number
  petals?: number
  leaves?: number
}

const months: Record<number, LakeMonth> = {
  1: { frost: 1 },
  2: { frost: .42, buds: .42 },
  3: { buds: 1, flowers: .34, petals: 2 },
  4: { buds: .75, flowers: 1, petals: 6 },
  5: { flowers: .46, willow: .52, petals: 4 },
  6: { willow: .86, fireflies: 8 },
  7: { willow: 1, fireflies: 15 },
  8: { willow: .85, fireflies: 10 },
  9: { willow: .4, maple: .64, leaves: 3 },
  10: { maple: 1, fullCanopy: true, leaves: 5 },
  11: { maple: .48, leaves: 7 },
  12: { frost: .68 },
}

export function lakeMonth(month?: number): LakeMonth | undefined {
  return month === undefined ? undefined : months[month]
}
