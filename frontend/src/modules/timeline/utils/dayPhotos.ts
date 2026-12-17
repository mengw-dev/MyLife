export interface PhotoAnchor {
  day: number
  x: number
  y: number
}

// 标题和日期在其他行排版。这里只分配有图节点的空间，避免无图日期挤掉相邻照片。
// 顶边至少留 8px，底边离曲线 60px，给日期、折页及圆点留白。
export function layoutDayPhotos<T extends PhotoAnchor>(points: T[], viewport: number, center: number) {
  const gap = 6
  const minimum = 36
  const candidates = points.map(point => {
    const distance = Math.abs(point.day - center)
    const t = Math.max(0, 1 - distance)
    const focus = t * t * (3 - 2 * t)
    const edge = point.y - 60
    const preferred = Math.min(82 + focus * 51, (edge - 8) * 1.5, 2 * Math.min(point.x, viewport - point.x) - 8)
    return { point, focus, edge, preferred, distance }
  }).filter(item => item.preferred >= minimum)
  // 仅当最小图宽也放不下时才让位。最靠近选中日期的图优先，其余由内向外排列。
  const kept: typeof candidates = []
  for (const item of candidates.sort((a, b) => a.distance - b.distance)) {
    if (!kept.some(other => Math.abs(item.point.x - other.point.x) < minimum + gap)) kept.push(item)
  }
  kept.sort((a, b) => a.point.x - b.point.x)
  // 相邻两图先按期望尺寸分配间距。左右约束分别计算、取小值，拖动时连续交接。
  return kept.map(({ point, focus, edge, preferred }, index) => {
    let width = preferred
    for (const neighbor of [kept[index - 1], kept[index + 1]]) {
      if (!neighbor) continue
      const available = 2 * (Math.abs(neighbor.point.x - point.x) - gap)
      const share = available * preferred / (preferred + neighbor.preferred)
      width = Math.min(width, Math.max(minimum, Math.min(share, available - minimum)))
    }
    return { point, edge, width, focus }
  })
}
