import { parseDateKey, toDateKey, validDateKey } from '@/shared/utils/date'
import { get } from '@/shared/api/http'
import type { PageResponse } from '@/shared/types/http'
import { ENTRY_TYPES, type EntryType, type TimelineRecordListItem } from '@/modules/timeline/types/timeline'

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

export function chapterRange(month: unknown) {
  if (typeof month !== 'string' || !validDateKey(month + '-01')) return
  const from = month + '-01'
  const last = parseDateKey(from)
  last.setMonth(last.getMonth() + 1, 0)
  return { from, to: toDateKey(last) }
}

export function readLibrary(q: string, types: string, page: number, range?: ReturnType<typeof chapterRange>) {
  // 只有搜索接口支持日期区间。显式限定目录的三种记录，保证不混入照片或知识笔记。
  if (range) {
    const selected = ENTRY_TYPES.filter(kind => !types || types.split(',').includes(kind))
    if (!selected.length) return Promise.reject(new Error('请选择有效的记录类型'))
    return get<PageResponse<LibraryItem>>('/search',
      { q, types: selected.join(','), ...range, page, pageSize: 50 }, { quiet: true })
  }
  return get<PageResponse<LibraryItem>>(
    '/timeline/records',
    { q, types: types || undefined, page, pageSize: libraryPageSize },
    { quiet: true },
  )
}
