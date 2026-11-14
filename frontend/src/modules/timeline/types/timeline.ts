import type { Pagination } from '@/shared/types/http'

export interface TimelineBounds { firstDate: string | null; lastDate: string | null; recentDate: string | null }

export type EntryType = 'diary' | 'study' | 'event'
export const ENTRY_TYPES: EntryType[] = ['diary', 'study', 'event']
export const ENTRY_LABELS: Record<EntryType, string> = { diary: '生活', study: '学习', event: '重要事件' }

export interface Counts {
  diaryCount: number
  studyCount: number
  eventCount: number
}

export interface TimelineStats extends Counts {
  preview?: TimelineEntrySummary | null
  hasRecords: boolean
}

export interface TimelineYearSummary extends TimelineStats {
  year: number
  title: string | null
  summary: string | null
  coverMediaId: string | null
}

export interface YearMonthStat extends TimelineStats {
  month: number
}

export interface TimelineYearDetail {
  year: number
  title: string | null
  summary: string | null
  coverMediaId: string | null
  months: YearMonthStat[]
  events: TimelineEntrySummary[]
  eventPagination: Pagination
}

export interface TimelineDayStat extends TimelineStats {
  date: string
}

export interface TimelineEntrySummary {
  type: EntryType
  id: string
  date: string
  title: string | null
  snippet: string
  stageId: string | null
  tagNames: string[]
  coverMediaId: string | null
  createdAt: string
  updatedAt: string
}

export interface TimelineDay {
  date: string
  diaries: TimelineEntrySummary[]
  studyRecords: TimelineEntrySummary[]
  events: TimelineEntrySummary[]
  counts: Counts
  pagination: Record<EntryType, Pagination>
}

export interface DayQuery {
  types?: string
  diaryPage?: number
  studyPage?: number
  eventPage?: number
  pageSize?: number
}

export interface ReadingEntry {
  title: string
  date: string
  content: string
  mediaIds: string[]
  tagNames: string[]
  understanding?: string | null
  questions?: string | null
}
