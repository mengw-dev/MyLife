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
export function readLibrary(q: string, types: string, page: number) {
  return get<PageResponse<LibraryItem>>(
    '/timeline/records',
    { q, types: types || undefined, page, pageSize: 20 },
    { quiet: true },
  )
}
