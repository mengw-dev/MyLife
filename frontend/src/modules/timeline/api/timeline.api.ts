import { ApiError, get, put } from '@/shared/api/http'
import type { Diary, ImportantEvent, StudyRecord } from '@/shared/types/entities'
import type {
  DayQuery,
  EntryType,
  MonthProfile,
  MonthProfileSaveRequest,
  ReadingEntry,
  TimelineBounds,
  TimelineDayDetail,
  TimelineMonthDetail,
  TimelineYearDetail,
  TimelineYearOverview,
} from '../types/timeline'

const quiet = { quiet: true }

export function isReviewVersionConflict(cause: unknown) {
  return cause instanceof ApiError && cause.code === 40908
}

export function fetchTimelineBounds(types?: string, stageId?: string) {
  return get<TimelineBounds>('/timeline/bounds', { types, stageId }, quiet)
}

export function fetchTimelineYears(types?: string, fromYear?: number, toYear?: number, stageId?: string) {
  return get<TimelineYearOverview[]>('/timeline/years', { types, fromYear, toYear, stageId }, quiet)
}

export function fetchYearDetail(year: number, types?: string, eventPage = 1, stageId?: string) {
  return get<TimelineYearDetail>(`/timeline/years/${year}`, { types, eventPage, stageId }, quiet)
}

export function fetchMonthDetail(year: number, month: number, types?: string, stageId?: string) {
  return get<TimelineMonthDetail>(`/timeline/months/${year}/${month}`, { types, stageId }, quiet)
}

export function fetchMonthProfile(year: number, month: number) {
  return get<MonthProfile>(`/month-profiles/${year}/${month}`, undefined, quiet)
}

export function saveMonthProfile(year: number, month: number, values: MonthProfileSaveRequest) {
  return put<MonthProfile>(`/month-profiles/${year}/${month}`, values, quiet)
}

export function fetchDayDetail(date: string, params: DayQuery = {}) {
  return get<TimelineDayDetail>(`/timeline/days/${date}`, params, quiet)
}

export async function fetchEntry(type: EntryType, id: string): Promise<ReadingEntry> {
  const encodedId = encodeURIComponent(id)
  if (type === 'diary') return diaryReading(await get<Diary>(`/diaries/${encodedId}`, undefined, quiet))
  if (type === 'study') return studyReading(await get<StudyRecord>(`/study-records/${encodedId}`, undefined, quiet))
  return eventReading(await get<ImportantEvent>(`/events/${encodedId}`, undefined, quiet))
}

export function diaryReading(record: Diary): ReadingEntry {
  return { ...record, date: record.recordDate }
}

export function studyReading(record: StudyRecord): ReadingEntry {
  return { ...record, date: record.studyDate, title: record.title || '学习记录', mediaIds: [] }
}

export function eventReading(record: ImportantEvent): ReadingEntry {
  return { ...record, date: record.eventDate, content: record.description ?? '' }
}
