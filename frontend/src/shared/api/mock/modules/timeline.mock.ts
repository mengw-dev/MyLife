import { registerMock, ok, mockFail, paginate } from '@/shared/api/mock/registry'
import { listMatchingRecords } from '../recordSearch'
import { mockDb } from '@/shared/api/mock/db'
import { requireMockUser } from '@/shared/api/mock/session'
import { snapshotTimeline } from '@/modules/timeline/demo/snapshotTimeline'

function buildTimelineSnapshot() {
  return snapshotTimeline({ diaries: mockDb.diaries, studyRecords: mockDb.records, events: mockDb.events, profiles: mockDb.yearProfiles })
}

export function registerTimelineMock() {
  registerMock('GET', '/timeline/records', (_p, _b, q, cfg) => {
    requireMockUser(cfg)
    const keyword = q.q ?? ''
    const types = q.types?.split(',') ?? ['diary', 'study', 'event']
    const page = Number(q.page ?? 1)
    const pageSize = Number(q.pageSize ?? 20)
    if (keyword.length > 200 || types.some(type => !['diary', 'study', 'event'].includes(type))
      || !Number.isInteger(page) || page < 1 || !Number.isInteger(pageSize) || pageSize < 1 || pageSize > 100) {
      throw mockFail(cfg, 400, 40001, '目录筛选条件不合法')
    }
    return ok(paginate(listMatchingRecords(types, keyword), page, pageSize))
  })
  registerMock('GET', '/timeline/bounds', (_p, _b, q, cfg) => {
    requireMockUser(cfg)
    return ok(buildTimelineSnapshot().bounds(q.types))
  })
  registerMock('GET', '/timeline/years', (_p, _b, q, cfg) => {
    requireMockUser(cfg)
    return ok(buildTimelineSnapshot().years(q.types, Number(q.fromYear ?? 1000), Number(q.toYear ?? 9999)))
  })
  registerMock('GET', '/timeline/years/:year', (p, _b, q, cfg) => {
    requireMockUser(cfg)
    return ok(buildTimelineSnapshot().year(Number(p.year), q.types, Number(q.eventPage ?? 1), Number(q.eventPageSize ?? 20)))
  })
  registerMock('GET', '/timeline/months/:year/:month', (p, _b, q, cfg) => {
    requireMockUser(cfg)
    return ok(buildTimelineSnapshot().month(Number(p.year), Number(p.month), q.types))
  })
  registerMock('GET', '/timeline/days/:date', (p, _b, q, cfg) => {
    requireMockUser(cfg)
    return ok(buildTimelineSnapshot().day(p.date, { types: q.types, diaryPage: Number(q.diaryPage ?? 1),
      studyPage: Number(q.studyPage ?? 1), eventPage: Number(q.eventPage ?? 1), pageSize: Number(q.pageSize ?? 20) }))
  })
}
