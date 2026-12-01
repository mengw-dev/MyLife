import { registerMock, ok, mockFail, paginate } from '@/shared/api/mock/registry'
import { listMatchingRecords } from '../recordSearch'
import { mockDb } from '@/shared/api/mock/db'
import { requireMockUser } from '@/shared/api/mock/session'
import { snapshotTimeline } from './timelineSnapshot'

function buildTimelineSnapshot(userId: string, stageId?: string, includeProfiles = true) {
  const matching = <T extends { stageId?: string | null }>(records: T[]) =>
    stageId ? records.filter(record => record.stageId === stageId) : records
  const diaries = matching(mockDb.diaries)
  const studyRecords = matching(mockDb.records)
  const events = matching(mockDb.events)
  const years = new Set([
    ...diaries.map(record => Number(record.recordDate.slice(0, 4))),
    ...studyRecords.map(record => Number(record.studyDate.slice(0, 4))),
    ...events.map(record => Number(record.eventDate.slice(0, 4))),
  ])
  const profiles = !includeProfiles ? []
    : stageId ? mockDb.yearProfiles.filter(profile => years.has(profile.year)) : mockDb.yearProfiles
  const monthProfiles = mockDb.monthProfiles.filter(profile => profile.userId === userId)
  return snapshotTimeline({ diaries, studyRecords, events, profiles, monthProfiles })
}

export function registerTimelineMock() {
  registerMock('PUT', '/month-profiles/:year/:month', (params, body, _q, cfg) => {
    const userId = requireMockUser(cfg)
    const year = Number(params.year), month = Number(params.month)
    const title = (body as { title?: unknown } | null)?.title
    if (!Number.isInteger(year) || year < 1000 || year > 9999
      || !Number.isInteger(month) || month < 1 || month > 12
      || (title != null && (typeof title !== 'string' || title.length > 120))) {
      throw mockFail(cfg, 400, 40001, '月度标题或日期不合法')
    }
    const saved = { year, month, title: title?.trim() || null }
    mockDb.monthProfiles = mockDb.monthProfiles.filter(profile =>
      profile.userId !== userId || profile.year !== year || profile.month !== month)
    if (saved.title) mockDb.monthProfiles.push({ ...saved, userId })
    return ok(saved)
  })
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
    const userId = requireMockUser(cfg)
    return ok(buildTimelineSnapshot(userId, q.stageId, !q.stageId).bounds(q.types, !q.stageId))
  })
  registerMock('GET', '/timeline/years', (_p, _b, q, cfg) => {
    const userId = requireMockUser(cfg)
    return ok(buildTimelineSnapshot(userId, q.stageId).years(q.types, Number(q.fromYear ?? 1000), Number(q.toYear ?? 9999)))
  })
  registerMock('GET', '/timeline/years/:year', (p, _b, q, cfg) => {
    const userId = requireMockUser(cfg)
    return ok(buildTimelineSnapshot(userId, q.stageId).year(Number(p.year), q.types, Number(q.eventPage ?? 1), Number(q.eventPageSize ?? 20)))
  })
  registerMock('GET', '/timeline/months/:year/:month', (p, _b, q, cfg) => {
    const userId = requireMockUser(cfg)
    return ok(buildTimelineSnapshot(userId, q.stageId).month(Number(p.year), Number(p.month), q.types))
  })
  registerMock('GET', '/timeline/days/:date', (p, _b, q, cfg) => {
    const userId = requireMockUser(cfg)
    return ok(buildTimelineSnapshot(userId, q.stageId).day(p.date, { types: q.types, diaryPage: Number(q.diaryPage ?? 1),
      studyPage: Number(q.studyPage ?? 1), eventPage: Number(q.eventPage ?? 1), pageSize: Number(q.pageSize ?? 20) }))
  })
}
