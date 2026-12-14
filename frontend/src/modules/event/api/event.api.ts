import { get, postForId, put, del } from '@/shared/api/http'
import type { ImportantEvent } from '@/shared/types/entities'
import type { PageResponse } from '@/shared/types/http'

export interface EventQuery {
  page?: number
  pageSize?: number
  from?: string
  to?: string
  stageId?: string
}

export interface EventSaveRequest {
  expectedVersion?: number
  title: string
  eventDate: string
  description?: string | null
  stageId?: string | null
  diaryId?: string | null
  mediaIds?: string[] | null
}

export interface EventUpdateRequest extends EventSaveRequest {
  expectedVersion: number
}

export const eventApi = {
  list: (query: EventQuery) =>
    get<PageResponse<ImportantEvent>>('/events', query, { quiet: true }),
  get: (id: string) => get<ImportantEvent>(`/events/${id}`),
  create: (payload: EventSaveRequest, requestKey: string) =>
    postForId('/events', payload, { headers: { 'Idempotency-Key': requestKey } }),
  update: (id: string, payload: EventUpdateRequest) => put<null>(`/events/${id}`, payload),
  remove: (id: string, expectedVersion?: number) =>
    del<null>(`/events/${id}`, { params: { expectedVersion } }),
}
