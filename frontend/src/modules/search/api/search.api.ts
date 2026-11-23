import { get } from '@/shared/api/http'
import type { PageResponse } from '@/shared/types/http'

export type SearchType = 'diary' | 'note' | 'study' | 'event'

export interface SearchItem {
  type: SearchType
  id: string
  title?: string | null
  date: string
  snippet: string
}

export interface SearchParams {
  q: string
  types?: string
  page?: number
  pageSize?: number
}

export function search(params: SearchParams): Promise<PageResponse<SearchItem>> {
  return get<PageResponse<SearchItem>>('/search', { ...params })
}
