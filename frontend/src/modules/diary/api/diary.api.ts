import type { WeatherCode } from '@/shared/types/weather'
import { ApiError, get, postForId, put, del } from '@/shared/api/http'
import type { Diary } from '@/shared/types/entities'
import type { PageResponse } from '@/shared/types/http'

export interface DiaryQuery {
  page?: number
  pageSize?: number
  ownedOnly?: boolean
  keyword?: string
  from?: string
  to?: string
  stageId?: string
}

/** 日记写请求体：PUT 全量替换语义 */
export interface DiarySaveRequest {
  weatherCode?: WeatherCode | null
  title: string
  content: string
  recordDate: string
  stageId?: string | null
  mediaIds?: string[]
}

export interface DiaryUpdateRequest extends DiarySaveRequest {
  expectedVersion: number
  removeIllustration?: boolean
}

const DIARY_VERSION_CONFLICT = 40902
const draftRevision = (revision?: number) => revision === undefined ? {} : { 'X-Diary-Draft-Revision': String(revision) }

export function isDiaryVersionConflict(cause: unknown): boolean {
  return cause instanceof ApiError && cause.code === DIARY_VERSION_CONFLICT
}

export const diaryApi = {
  list: (query: DiaryQuery) => get<PageResponse<Diary>>('/diaries', query),
  get: (id: string) => get<Diary>(`/diaries/${id}`, undefined, { quiet: true }),
  create: (payload: DiarySaveRequest, requestKey: string, revision?: number) =>
    postForId('/diaries', payload, {
      headers: { 'Idempotency-Key': requestKey, ...draftRevision(revision) }, quiet: true,
    }),
  update: (id: string, payload: DiaryUpdateRequest, revision?: number) =>
    put<null>(`/diaries/${id}`, payload, { headers: draftRevision(revision), quiet: true }),
  remove: (id: string, expectedVersion?: number) =>
    del<null>(`/diaries/${id}`, { params: { expectedVersion } }),
}
