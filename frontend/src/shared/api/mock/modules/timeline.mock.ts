import { registerMock, ok } from '@/shared/api/mock/registry'
import { mockDb } from '@/shared/api/mock/db'
import { requireMockUser } from '@/shared/api/mock/session'
import { snapshotTimeline } from '@/modules/timeline/demo/snapshotTimeline'

function snapshot() {
  return snapshotTimeline({ diaries: mockDb.diaries, studyRecords: mockDb.records, events: mockDb.events, profiles: mockDb.yearProfiles })
}

export function registerTimelineMock() {
  registerMock('GET', '/timeline/bounds', (_p, _b, q, cfg) => {
    requireMockUser(cfg)
    return ok(snapshot().bounds(q.types))
  })
  registerMock('GET', '/timeline/years', (_p, _b, q, cfg) => {
    requireMockUser(cfg)
    return ok(snapshot().years(q.types, Number(q.fromYear ?? 1000), Number(q.toYear ?? 9999)))
  })
  registerMock('GET', '/timeline/years/:year', (p, _b, q, cfg) => {
    requireMockUser(cfg)
    return ok(snapshot().year(Number(p.year), q.types, Number(q.eventPage ?? 1), Number(q.eventPageSize ?? 20)))
  })
  registerMock('GET', '/timeline/months/:year/:month', (p, _b, q, cfg) => {
    requireMockUser(cfg)
    return ok(snapshot().month(Number(p.year), Number(p.month), q.types))
  })
  registerMock('GET', '/timeline/days/:date', (p, _b, q, cfg) => {
    requireMockUser(cfg)
    return ok(snapshot().day(p.date, { types: q.types, diaryPage: Number(q.diaryPage ?? 1),
      studyPage: Number(q.studyPage ?? 1), eventPage: Number(q.eventPage ?? 1), pageSize: Number(q.pageSize ?? 20) }))
  })
}
