import { registerMock, mockFail, ok, paginate } from '@/shared/api/mock/registry'
import { validDateKey } from '@/shared/utils/date'
import { listMatchingRecords } from '../recordSearch'
import { requireMockUser } from '@/shared/api/mock/session'
export function registerSearchMock(): void {
  registerMock('GET', '/search', (_p, _b, q, cfg) => {
    requireMockUser(cfg)
    const keyword = (q.q ?? '').trim()
    const { stageId, from, to } = q
    const wanted = q.types === undefined ? undefined : q.types.split(',')
    if (q.q === undefined || q.q.length > 200 || wanted?.some(type => !['diary', 'note', 'study', 'event', 'media'].includes(type))
      || (stageId !== undefined && !/^[1-9]\d{0,18}$/.test(stageId))
      || (from !== undefined && !validDateKey(from)) || (to !== undefined && !validDateKey(to))
      || (from && to && from > to)) {
      throw mockFail(cfg, 400, 40001, '搜索条件不合法')
    }
    const items = listMatchingRecords(wanted ?? ['diary', 'note', 'study', 'event', 'media'], keyword, { stageId, from, to })
    return ok(paginate(items, q, cfg, 10))
  })
}
