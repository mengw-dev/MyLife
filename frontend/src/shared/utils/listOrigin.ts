// 只回放列表筛选和年鉴视角，不从来源地址触发创建、编辑或其他命令。
const listKeys = new Set([
  'page', 'pageSize', 'keyword', 'categoryId', 'from', 'to', 'stageId', 'fromCatalog',
  'types', 'diaryPage', 'studyPage', 'eventPage', 'fromYearbook', 'center', 'scale', 'offset',
])

export function listOrigin(from: unknown, path: string) {
  if (typeof from !== 'string' || !(from === path || from.startsWith(path + '?'))) return
  const params = new URLSearchParams(from.slice(path.length))
  const query = Object.fromEntries([...params].filter(([key]) => listKeys.has(key)))
  return { path, query }
}
