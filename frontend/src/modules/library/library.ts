import { get } from '@/shared/api/http'
import type { PageResponse } from '@/shared/types/http'
import type { EntryType } from '@/modules/timeline/types/timeline'

export interface LibraryItem {
  type: EntryType
  id: string
  title: string | null
  date: string
  snippet: string
}

export const itemKey = (item: LibraryItem) => item.type + '-' + item.id
export function readLibrary(q: string, types: string, page: number) {
  return get<PageResponse<LibraryItem>>('/timeline/records', {q, types:types || undefined, page, pageSize:20}, {quiet:true})
}
