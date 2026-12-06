import { get } from '@/shared/api/http'
import type { PageResponse } from '@/shared/types/http'
import type { TimelineRecordListItem } from '@/modules/timeline/types/timeline'

export type SearchType = 'diary' | 'note' | 'study' | 'event' | 'media'

export type SearchItem = TimelineRecordListItem<SearchType>

export interface SearchParams {
  q: string
  types?: string
  stageId?: string
  from?: string
  to?: string
  page?: number
  pageSize?: number
}

export function search(params: SearchParams): Promise<PageResponse<SearchItem>> {
  return get<PageResponse<SearchItem>>('/search', { ...params })
}
