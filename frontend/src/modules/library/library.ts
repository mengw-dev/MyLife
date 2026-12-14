import { get } from '@/shared/api/http'
import type { PageResponse } from '@/shared/types/http'
import type { EntryType, TimelineRecordListItem } from '@/modules/timeline/types/timeline'

export type LibraryItem = TimelineRecordListItem<EntryType>

export type LibraryTarget = Pick<LibraryItem, 'type' | 'id'>
export const itemKey = (item: LibraryTarget) => item.type + '-' + item.id

export function readLibraryTarget(key: unknown): LibraryTarget | undefined {
  const match = typeof key === 'string' && /^(diary|study|event)-([1-9]\d{0,18})$/.exec(key)
  return match ? { type: match[1] as EntryType, id: match[2] } : undefined
}
export const libraryPageSize = 20

interface DayMark { type: EntryType; date: string }
export interface LibraryPosition {
  offset: number
  count: number
  previousDate?: string
  nextDate?: string
}

export function readLibraryCalendar(q: string, types: string, month: string) {
  return get<DayMark[]>('/timeline/records/calendar',
    { q, types: types || undefined, date: month + '-01' }, { quiet: true })
}

export function readLibraryPosition(q: string, types: string, date: string) {
  return get<LibraryPosition>('/timeline/records/position',
    { q, types: types || undefined, date }, { quiet: true })
}

export function readLibrary(q: string, types: string, page: number) {
  return get<PageResponse<LibraryItem>>(
    '/timeline/records',
    { q, types: types || undefined, page, pageSize: libraryPageSize },
    { quiet: true },
  )
}
