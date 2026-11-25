import { registerMock, mockFail, ok, paginate } from '@/shared/api/mock/registry'
import { listMatchingRecords } from '../recordSearch'
import { requireMockUser } from '@/shared/api/mock/session'
export function registerSearchMock(): void {
  registerMock('GET', '/search', (_p, _b, q, cfg) => {
    requireMockUser(cfg)
    const keyword = (q.q ?? '').trim()
    const page = Number(q.page ?? 1)
    const pageSize = Number(q.pageSize ?? 10)
    const wanted = q.types === undefined ? undefined : q.types.split(',')
    if (q.q === undefined || q.q.length > 100 || wanted?.some(type => !['diary', 'note', 'study', 'event'].includes(type))
      || !Number.isInteger(page) || page < 1 || !Number.isInteger(pageSize) || pageSize < 1 || pageSize > 100) {
      throw mockFail(cfg, 400, 40001, '搜索条件不合法')
    }
    const items = listMatchingRecords(wanted ?? ['diary', 'note', 'study', 'event'], keyword)
    return ok(paginate(items, page, pageSize))
  })
}
