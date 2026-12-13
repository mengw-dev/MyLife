import type { WeatherCode } from '@/shared/types/weather'
import type { Pagination } from '@/shared/types/http'

export interface TimelineBounds {
  firstDate: string | null
  lastDate: string | null
  recentDate: string | null
}

export type EntryType = 'diary' | 'study' | 'event'
export const ENTRY_TYPES: EntryType[] = ['diary', 'study', 'event']
export const ENTRY_LABELS: Record<EntryType, string> = { diary: '生活日记', study: '学习记录', event: '重要事件' }

export interface TimelineRecordListItem<Type extends string> {
  type: Type
  id: string
  title?: string | null
  date: string
  snippet: string
  coverMediaId?: string | null
}

export interface TimelineCounts {
  diaryCount: number
  studyCount: number
  eventCount: number
}

export interface TimelinePeriodOverview extends TimelineCounts {
  preview?: TimelineEntrySummary | null
  hasRecords: boolean
}

export interface TimelineYearOverview extends TimelinePeriodOverview {
  year: number
  title: string | null
  summary: string | null
  coverMediaId: string | null
  illustrationId?: string | null
}

export interface TimelineMonthOverview extends TimelinePeriodOverview {
  month: number
  title: string | null
  coverMediaId: string | null
  hasSummary: boolean
}

export interface TimelineYearDetail {
  year: number
  title: string | null
  summary: string | null
  coverMediaId: string | null
  illustrationId?: string | null
  months: TimelineMonthOverview[]
  events: TimelineEntrySummary[]
  eventPagination: Pagination
}

export interface TimelineDayOverview extends TimelinePeriodOverview {
  weatherCode?: WeatherCode | null
  date: string
}

export interface MonthProfile {
  year: number
  month: number
  title: string | null
  summary: string | null
  coverMediaId: string | null
  version?: number
}

export interface MonthProfileSaveRequest {
  title: string | null
  summary?: string | null
  coverMediaId?: string | null
  expectedVersion?: number
}

export interface TimelineMonthDetail extends Pick<MonthProfile, 'year' | 'month' | 'title'> {
  days: TimelineDayOverview[]
}

export interface TimelineEntrySummary {
  type: EntryType
  id: string
  date: string
  title: string | null
  snippet: string
  stageId: string | null
  coverMediaId: string | null
  illustrationId?: string | null
  createdAt: string
  updatedAt: string
}

export interface TimelineDayDetail {
  date: string
  diaries: TimelineEntrySummary[]
  studyRecords: TimelineEntrySummary[]
  events: TimelineEntrySummary[]
  counts: TimelineCounts
  pagination: Record<EntryType, Pagination>
}

export interface DayQuery {
  types?: string
  stageId?: string
  diaryPage?: number
  studyPage?: number
  eventPage?: number
  pageSize?: number
}

export interface ReadingEntry {
  weatherCode?: WeatherCode | null
  title: string
  date: string
  content: string
  mediaIds: string[]
  illustrationId?: string | null
  understanding?: string | null
  questions?: string | null
}
