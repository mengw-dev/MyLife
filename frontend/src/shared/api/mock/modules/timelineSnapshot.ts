import type { Diary, ImportantEvent, StudyRecord, YearProfile } from '@/shared/types/entities'
import { todayKey } from '@/shared/utils/date'
import { diaryReading, eventReading, studyReading } from '@/modules/timeline/api/timeline.api'
import type {
  TimelineCounts,
  DayQuery,
  EntryType,
  MonthProfile,
  ReadingEntry,
  TimelineEntrySummary,
  TimelineMonthDetail,
} from '@/modules/timeline/types/timeline'

interface Snapshot {
  diaries: readonly Diary[]
  studyRecords: readonly StudyRecord[]
  events: readonly ImportantEvent[]
  profiles: readonly YearProfile[]
  monthProfiles?: readonly MonthProfile[]
}

function summarize(type: EntryType, record: ReadingEntry, original: Diary | StudyRecord | ImportantEvent): TimelineEntrySummary {
  const snippet = [...record.content].slice(0, 160).join('').replaceAll('<', '‹').replaceAll('>', '›').replace(/\s+/g, ' ').trim()
  return { type, id: original.id, date: record.date, title: original.title, snippet,
    stageId: original.stageId, coverMediaId: record.mediaIds[0] ?? null,
    createdAt: original.createdAt, updatedAt: original.updatedAt }
}

function pageOf<T>(records: readonly T[], page: number, pageSize: number) {
  return {
    entries: records.slice((page - 1) * pageSize, page * pageSize),
    pagination: { page, pageSize, total: records.length, pages: Math.ceil(records.length / pageSize) },
  }
}

function countsOf(entries: TimelineEntrySummary[]): TimelineCounts {
  return {
    diaryCount: entries.filter(e => e.type === 'diary').length,
    studyCount: entries.filter(e => e.type === 'study').length,
    eventCount: entries.filter(e => e.type === 'event').length,
  }
}

function statsOf(entries: TimelineEntrySummary[]) {
  const order = { diary: 0, study: 1, event: 2 }
  const preview = [...entries].sort((a,b) => Number(b.type === 'event') - Number(a.type === 'event') || a.date.localeCompare(b.date) || order[a.type]-order[b.type] || a.createdAt.localeCompare(b.createdAt) || a.id.localeCompare(b.id,'en',{numeric:true}))[0] ?? null
  return { ...countsOf(entries), hasRecords: entries.length > 0, preview }
}

export function snapshotTimeline(snapshot: Snapshot) {
  const entries = [
    ...snapshot.diaries.map(r => summarize('diary', diaryReading(r), r)),
    ...snapshot.studyRecords.map(r => summarize('study', studyReading(r), r)),
    ...snapshot.events.map(r => summarize('event', eventReading(r), r)),
  ]
  const matching = (prefix: string, types?: string) => {
    const selected = types?.split(',')
    return entries.filter(e => e.date.startsWith(prefix) && (!selected || selected.includes(e.type)))
  }
  function profile(year: number) {
    const profile = snapshot.profiles.find(p => p.year === year)
    return { year, title: profile?.title ?? null, summary: profile?.summary ?? null, coverMediaId: profile?.coverMediaId ?? null }
  }
  const monthProfile = (year: number, month: number) => snapshot.monthProfiles?.find(p => p.year === year && p.month === month)
  return {
    bounds(types?: string, includeMonthProfiles = true) {
      const dates = matching('', types).map(e => e.date).sort()
      const monthDates = includeMonthProfiles
        ? (snapshot.monthProfiles ?? []).map(p => `${p.year}-${String(p.month).padStart(2, '0')}-01`)
        : []
      const all = [...dates, ...snapshot.profiles.map(p => `${p.year}-01-01`), ...monthDates].sort()
      return { firstDate: all[0] ?? null, lastDate: all.at(-1) ?? null,
        recentDate: dates.filter(d => d <= todayKey()).at(-1) ?? null }
    },
    years(types?: string, fromYear = 1000, toYear = 9999) {
      const years = new Set([...snapshot.profiles.map(p => p.year), ...matching('', types).map(e => Number(e.date.slice(0, 4)))])
      return [...years].filter(y => y >= fromYear && y <= toYear).sort((a, b) => a - b)
        .map(y => ({ ...profile(y), ...statsOf(matching(String(y), types)) }))
    },
    year(year: number, types?: string, page = 1, size = 20) {
      const rows = matching(String(year), types)
      const events = rows.filter(e => e.type === 'event').sort((a, b) => a.date.localeCompare(b.date) || a.id.localeCompare(b.id, 'en', { numeric: true }))
      const result = pageOf(events, page, size)
      return {
        ...profile(year), events: result.entries, eventPagination: result.pagination,
        months: Array.from({ length: 12 }, (_, index) => {
          const month = index + 1
          const review = monthProfile(year, month)
          return {
            month, title: review?.title ?? null, coverMediaId: review?.coverMediaId ?? null,
            hasSummary: !!review?.summary, ...statsOf(rows.filter(e => Number(e.date.slice(5, 7)) === month)),
          }
        }),
      }
    },
    month(year: number, month: number, types?: string): TimelineMonthDetail {
      const rows = matching(`${year}-${String(month).padStart(2, '0')}`, types)
      const days = [...new Set(rows.map(e => e.date))].sort().map(date => {
        const daily = rows.filter(e => e.date === date)
        const codes = new Set(snapshot.diaries.filter(d => d.recordDate === date && d.weatherCode
          && daily.some(e => e.type === 'diary' && e.id === d.id)).map(d => d.weatherCode))
        return { date, ...statsOf(daily), weatherCode: codes.size === 1 ? [...codes][0] : null }
      })
      return { year, month, title: monthProfile(year, month)?.title ?? null, days }
    },
    day(date: string, query: DayQuery = {}) {
      const rows = matching(date, query.types).sort((a, b) => a.createdAt.localeCompare(b.createdAt) || a.id.localeCompare(b.id, 'en', { numeric: true }))
      const size = query.pageSize ?? 20
      const diary = pageOf(rows.filter(e => e.type === 'diary'), query.diaryPage ?? 1, size)
      const study = pageOf(rows.filter(e => e.type === 'study'), query.studyPage ?? 1, size)
      const event = pageOf(rows.filter(e => e.type === 'event'), query.eventPage ?? 1, size)
      return { date, diaries: diary.entries, studyRecords: study.entries, events: event.entries,
        counts: countsOf(rows), pagination: { diary: diary.pagination, study: study.pagination, event: event.pagination } }
    },
  }
}
