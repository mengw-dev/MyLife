import { registerMock, ok, okPage, paginate } from '@/shared/api/mock/registry'
import { mockDb } from '@/shared/api/mock/db'
import { requireMockUser } from '@/shared/api/mock/session'
import { snapshotTimeline } from '@/modules/timeline/demo/snapshotTimeline'

function buildTimelineSnapshot() {
  return snapshotTimeline({ diaries: mockDb.diaries, studyRecords: mockDb.records, events: mockDb.events, profiles: mockDb.yearProfiles })
}

export function registerTimelineMock() {
  registerMock('GET', '/timeline/records', (_p, _b, q, cfg) => {
    requireMockUser(cfg)
    const keyword = (q.q || '').trim().toLowerCase()
    const types = q.types?.split(',')
    const rows = [
      ...mockDb.diaries.map(d => ({type:'diary', id:d.id, date:d.recordDate, title:d.title, body:d.content, extra:''})),
      ...mockDb.records.map(r => ({type:'study', id:r.id, date:r.studyDate, title:r.title, body:r.content, extra:[r.understanding,r.questions].join(' ')})),
      ...mockDb.events.map(e => ({type:'event', id:e.id, date:e.eventDate, title:e.title, body:e.description || '', extra:''})),
    ].filter(r => (!types || types.includes(r.type)) && [r.title,r.body,r.extra].join(' ').toLowerCase().includes(keyword))
      .sort((a,b) => b.date.localeCompare(a.date) || a.type.localeCompare(b.type) || b.id.localeCompare(a.id, undefined, {numeric:true}))
      .map(({body,extra: _extra,...r}) => ({...r,snippet:body.slice(0,160)}))
    const page = paginate(rows, Number(q.page || 1), Number(q.pageSize || 20))
    return okPage(page.records, page.page, page.pageSize, page.total)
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
