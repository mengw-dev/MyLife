import type { LifeStageSnapshot } from './api/life-stage.api'

const labels = {
  name: '名称',
  startDate: '开始日期',
  endDate: '结束日期',
  description: '介绍',
  coverMediaId: '封面照片',
  sortOrder: '排序',
} satisfies Record<keyof LifeStageSnapshot, string>

// 只把本次手动修改的字段带到最新版本；两端都改过且不同的值要显式核对。
export function mergeStageFields(
  original: LifeStageSnapshot,
  local: LifeStageSnapshot,
  latest: LifeStageSnapshot,
) {
  const fields = { ...latest }
  const conflicts: string[] = []
  for (const key of Object.keys(labels) as (keyof LifeStageSnapshot)[]) {
    if (local[key] === original[key]) continue
    if (latest[key] !== original[key] && latest[key] !== local[key]) {
      conflicts.push(labels[key] + '：' + (latest[key] ?? '未设置'))
    }
    Object.assign(fields, { [key]: local[key] })
  }
  return { fields, conflicts }
}
