import { registerMock, ok, mockFail, paginate, paginationValue } from '@/shared/api/mock/registry'
import { validDateKey } from '@/shared/utils/date'
import { listMatchingRecords } from '../recordSearch'
import { mockDb, nextId } from '@/shared/api/mock/db'
import type { MonthProfile, MonthProfileSaveRequest } from '@/modules/timeline/types/timeline'
import type { YearHighlight, YearProfile } from '@/shared/types/entities'
import { requireMockUser } from '@/shared/api/mock/session'
import { snapshotTimeline } from './timelineSnapshot'

function parseReviewPeriod(params: Record<string, string>, cfg: Parameters<typeof mockFail>[0]) {
  const year = Number(params.year), month = Number(params.month)
  if (!Number.isInteger(year) || year < 1000 || year > 9999 || !Number.isInteger(month) || month < 1 || month > 12) {
    throw mockFail(cfg, 400, 40001, '月份无效')
  }
  return { year, month }
}

function findMonthReview(userId: string, year: number, month: number) {
  return mockDb.monthProfiles.find(profile => profile.userId === userId && profile.year === year && profile.month === month)
}

function findYearHighlight({ type, id }: Pick<YearHighlight, 'type' | 'id'>): YearHighlight | undefined {
  if (type === 'diary') {
    const row = mockDb.diaries.find(item => item.id === id)
    return row && { type, id, title: row.title, date: row.recordDate }
  }
  if (type === 'event') {
    const row = mockDb.events.find(item => item.id === id)
    return row && { type, id, title: row.title, date: row.eventDate }
  }
  if (type === 'photo') {
    const row = mockDb.medias.find(item => item.id === id)
    return row && { type, id, title: row.description || row.originalName, date: row.takenDate }
  }
}

function readYearHighlights(profile: YearProfile) {
  return { ...profile, highlights: (profile.highlights ?? []).flatMap(item => findYearHighlight(item) ?? []) }
}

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
  const monthProfiles = mockDb.monthProfiles.filter(profile => profile.userId === userId
    && (profile.title || profile.summary || profile.coverMediaId) && (!stageId || years.has(profile.year)))
  return snapshotTimeline({ diaries, studyRecords, events, profiles, monthProfiles })
}

export function registerTimelineMock() {
  function checkVersion(cfg: Parameters<typeof mockFail>[0], key: string, expected?: number) {
    const version = mockDb.reviewVersions.get(key) ?? 0
    if ((expected ?? 0) !== version) {
      throw mockFail(cfg, 409, 40908, '回顾已在另一处修改，请先核对最新内容')
    }
    return version + 1
  }
  registerMock('GET', '/month-profiles/:year/:month', (params, _body, _q, cfg) => {
    const userId = requireMockUser(cfg)
    const { year, month } = parseReviewPeriod(params, cfg)
    const review = findMonthReview(userId, year, month)
    return ok({ year, month, title: review?.title ?? null, summary: review?.summary ?? null,
      coverMediaId: review?.coverMediaId ?? null, version: mockDb.reviewVersions.get(`${year}-${month}`) ?? 0 })
  })
  registerMock('PUT', '/month-profiles/:year/:month', (params, body, _q, cfg) => {
    const userId = requireMockUser(cfg)
    const { year, month } = parseReviewPeriod(params, cfg)
    const { title, summary, coverMediaId, expectedVersion } = (body ?? {}) as MonthProfileSaveRequest
    const versionKey = `${year}-${month}`
    const version = checkVersion(cfg, versionKey, expectedVersion)
    if ((title != null && (typeof title !== 'string' || title.length > 120))
      || (summary != null && (typeof summary !== 'string' || summary.length > 10000))
      || (coverMediaId != null && !/^[1-9]\d*$/.test(String(coverMediaId)))) {
      throw mockFail(cfg, 400, 40001, '月度回顾资料无效')
    }
    const previous = findMonthReview(userId, year, month)
    const selectedCover = coverMediaId === undefined ? previous?.coverMediaId ?? null
      : coverMediaId === null ? null : String(coverMediaId)
    if (selectedCover && !mockDb.medias.some(photo => photo.id === selectedCover && !photo.templatePhoto)) {
      throw mockFail(cfg, 404, 40401, '照片不存在')
    }
    const saved: MonthProfile = {
      year, month, title: title?.trim() || null,
      summary: summary === undefined ? previous?.summary ?? null : summary?.trim() || null,
      coverMediaId: selectedCover,
      version,
    }
    mockDb.monthProfiles = mockDb.monthProfiles.filter(profile =>
      profile.userId !== userId || profile.year !== year || profile.month !== month)
    if (saved.title || saved.summary || saved.coverMediaId) mockDb.monthProfiles.push({ ...saved, userId })
    mockDb.reviewVersions.set(versionKey, version)
    return ok(saved)
  })
  registerMock('GET', '/year-profiles', (_p, _b, _q, cfg) => {
    requireMockUser(cfg)
    return ok([...mockDb.yearProfiles].sort((a, b) => b.year - a.year).map(readYearHighlights))
  })
  registerMock('GET', '/year-profiles/:year', (params, _body, _q, cfg) => {
    requireMockUser(cfg)
    const year = Number(params.year)
    if (!Number.isInteger(year) || year < 1000 || year > 9999) throw mockFail(cfg, 400, 40001, '年份无效')
    const row = mockDb.yearProfiles.find(profile => profile.year === year)
    return ok(row ? readYearHighlights(row) : { year, title: null, summary: null, coverMediaId: null,
      version: mockDb.reviewVersions.get(String(year)) ?? 0, highlights: [] })
  })
  registerMock('PUT', '/year-profiles/:year', (params, body, _q, cfg) => {
    requireMockUser(cfg)
    const year = Number(params.year)
    if (!Number.isInteger(year) || year < 1000 || year > 9999) throw mockFail(cfg, 400, 40001, '年份无效')
    const values = body as (Partial<Pick<YearProfile, 'title' | 'summary' | 'coverMediaId'>> &
      { expectedVersion?: number; highlights?: Pick<YearHighlight, 'type' | 'id'>[] | null }) | null
    const version = checkVersion(cfg, String(year), values?.expectedVersion)
    const current = mockDb.yearProfiles.find(row => row.year === year)
    const refs = values?.highlights
    let selected = current?.highlights ?? []
    if (refs != null) {
      if (!Array.isArray(refs) || refs.length > 20 || refs.some(item =>
        !item || !['diary', 'event', 'photo'].includes(item.type) || !/^[1-9]\d*$/.test(item.id))
        || new Set(refs.map(item => `${item.type}:${item.id}`)).size !== refs.length) {
        throw mockFail(cfg, 400, 40001, '年度精选无效')
      }
      selected = refs.map(item => {
        const found = findYearHighlight(item)
        if (!found) throw mockFail(cfg, 404, 40401, '年度精选中的记录不存在')
        return found
      })
    }
    const now = new Date().toISOString()
    const saved: YearProfile = {
      id: current?.id ?? nextId(), year,
      title: values?.title ?? null, summary: values?.summary ?? null, coverMediaId: values?.coverMediaId ?? null,
      createdAt: current?.createdAt ?? now, updatedAt: now, version, highlights: selected,
    }
    mockDb.yearProfiles = [...mockDb.yearProfiles.filter(row => row.year !== year), saved]
    mockDb.reviewVersions.set(String(year), version)
    return ok(readYearHighlights(saved))
  })
  registerMock('DELETE', '/year-profiles/:year', (params, _b, q, cfg) => {
    requireMockUser(cfg)
    const year = Number(params.year)
    if (!Number.isInteger(year) || year < 1000 || year > 9999) throw mockFail(cfg, 400, 40001, '年份无效')
    const version = checkVersion(cfg, String(year), q.expectedVersion === undefined ? undefined : Number(q.expectedVersion))
    mockDb.yearProfiles = mockDb.yearProfiles.filter(row => row.year !== year)
    mockDb.reviewVersions.set(String(year), version)
    return ok(null)
  })
  function catalog(q: Record<string, string>, cfg: Parameters<typeof mockFail>[0]) {
    requireMockUser(cfg)
    const keyword = q.q ?? ''
    const types = q.types?.split(',') ?? ['diary', 'study', 'event']
    if (keyword.length > 200 || types.some(type => !['diary', 'study', 'event'].includes(type))) {
      throw mockFail(cfg, 400, 40001, '目录筛选条件不合法')
    }
    return listMatchingRecords(types, keyword)
  }
  registerMock('GET', '/timeline/records', (_p, _b, q, cfg) => ok(paginate(catalog(q, cfg), q, cfg)))
  registerMock('GET', '/timeline/records/calendar', (_p, _b, q, cfg) => {
    const records = catalog(q, cfg)
    if (!validDateKey(q.date)) throw mockFail(cfg, 400, 40001, '日期无效')
    const month = q.date.slice(0, 7)
    const marks = new Map<string, { type: string; date: string }>()
    for (const { type, date } of records) {
      if (date.startsWith(month)) marks.set(type + date, { type, date })
    }
    return ok([...marks.values()])
  })
  registerMock('GET', '/timeline/records/position', (_p, _b, q, cfg) => {
    const records = catalog(q, cfg)
    if (!validDateKey(q.date)) throw mockFail(cfg, 400, 40001, '日期无效')
    const offset = records.filter(row => row.date > q.date).length
    const count = records.filter(row => row.date === q.date).length
    return ok({ offset, count, previousDate: records[offset + count]?.date, nextDate: records[offset - 1]?.date })
  })
  registerMock('GET', '/timeline/page-index', (_p, _b, q, cfg) => {
    requireMockUser(cfg)
    const types = q.types?.split(',')
    if (types?.some(type => !['diary', 'study', 'event'].includes(type))
      || (q.stageId !== undefined && !/^[1-9]\d{0,18}$/.test(q.stageId))) {
      throw mockFail(cfg, 400, 40001, '书页筛选条件不合法')
    }
    const dates = new Set<string>()
    const matches = new Set<string>()
    function add(type: string, date: string, stageId?: string | null) {
      dates.add(date)
      if ((!types || types.includes(type)) && (!q.stageId || q.stageId === stageId)) matches.add(date)
    }
    for (const row of mockDb.diaries) add('diary', row.recordDate, row.stageId)
    for (const row of mockDb.events) add('event', row.eventDate, row.stageId)
    for (const row of mockDb.records) add('study', row.studyDate, row.stageId)
    const filtered = q.stageId || (types && new Set(types).size < 3)
    return ok({ dates: [...dates].sort(), matchingDates: filtered ? [...matches].sort() : null })
  })
  registerMock('GET', '/timeline/bounds', (_p, _b, q, cfg) => {
    const userId = requireMockUser(cfg)
    return ok(buildTimelineSnapshot(userId, q.stageId, !q.stageId).bounds(q.types, !q.stageId))
  })
  registerMock('GET', '/timeline/years', (_p, _b, q, cfg) => {
    const userId = requireMockUser(cfg)
    return ok(buildTimelineSnapshot(userId, q.stageId).years(
      q.types, Number(q.fromYear ?? 1000), Number(q.toYear ?? 9999), !q.stageId,
    ))
  })
  registerMock('GET', '/timeline/years/:year', (p, _b, q, cfg) => {
    const userId = requireMockUser(cfg)
    const page = paginationValue(q.eventPage, cfg, 1)
    const pageSize = paginationValue(q.eventPageSize, cfg, 20, 100)
    return ok(buildTimelineSnapshot(userId, q.stageId).year(Number(p.year), q.types, page, pageSize))
  })
  registerMock('GET', '/timeline/months/:year/:month', (p, _b, q, cfg) => {
    const userId = requireMockUser(cfg)
    return ok(buildTimelineSnapshot(userId, q.stageId).month(Number(p.year), Number(p.month), q.types))
  })
  registerMock('GET', '/timeline/days/:date', (p, _b, q, cfg) => {
    const userId = requireMockUser(cfg)
    return ok(buildTimelineSnapshot(userId, q.stageId).day(p.date, {
      types: q.types,
      diaryPage: paginationValue(q.diaryPage, cfg, 1),
      studyPage: paginationValue(q.studyPage, cfg, 1),
      eventPage: paginationValue(q.eventPage, cfg, 1),
      pageSize: paginationValue(q.pageSize, cfg, 20, 100),
    }))
  })
}
