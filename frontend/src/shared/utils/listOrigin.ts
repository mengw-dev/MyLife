// 只回放列表筛选和年鉴视角，不从来源地址触发创建、编辑或其他命令。
const listKeys = new Set([
  'page', 'pageSize', 'keyword', 'categoryId', 'from', 'to', 'stageId', 'fromCatalog',
  'types', 'diaryPage', 'studyPage', 'eventPage', 'fromYearbook', 'center', 'scale', 'offset',
])

const dayKeys = new Set(['focusType', 'focusId', 'source', 'back', 'temporary', 'resumeDate'])

export function listOrigin(from: unknown, path: string) {
  if (typeof from !== 'string' || !(from === path || from.startsWith(path + '?'))) return
  const params = new URLSearchParams(from.slice(path.length))
  const query = Object.fromEntries([...params].filter(([key]) => listKeys.has(key)
    || (/^\/timeline\/day\/\d{4}-\d{2}-\d{2}$/.test(path) && dayKeys.has(key))))
  return { path, query }
}
