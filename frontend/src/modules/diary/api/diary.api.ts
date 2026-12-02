import { ApiError, get, post, put, del } from '@/shared/api/http'
import type { Diary, MediaFile } from '@/shared/types/entities'
import type { PageResponse } from '@/shared/types/http'

export interface DiaryQuery {
  page?: number
  pageSize?: number
  keyword?: string
  from?: string
  to?: string
  stageId?: string
}

/** 日记写请求体：PUT 全量替换语义 */
export interface DiarySaveRequest {
  title: string
  content: string
  recordDate: string
  stageId?: string | null
  mediaIds?: string[]
}

export interface DiaryUpdateRequest extends DiarySaveRequest {
  expectedVersion: number
}

const DIARY_VERSION_CONFLICT = 40902

export function isDiaryVersionConflict(cause: unknown): boolean {
  return cause instanceof ApiError && cause.code === DIARY_VERSION_CONFLICT
}

export const diaryApi = {
  list: (query: DiaryQuery) => get<PageResponse<Diary>>('/diaries', query),
  get: (id: string) => get<Diary>(`/diaries/${id}`, undefined, { quiet: true }),
  create: (payload: DiarySaveRequest, requestKey: string) =>
    post<{ id: string }>('/diaries', payload, { headers: { 'Idempotency-Key': requestKey }, quiet: true }),
  update: (id: string, payload: DiaryUpdateRequest) => put<null>(`/diaries/${id}`, payload, { quiet: true }),
  remove: (id: string) => del<null>(`/diaries/${id}`),
}

/** 照片选项：取媒体库第一页（供日记/事件的照片多选下拉使用） */
export function fetchMediaFirstPage(pageSize = 24): Promise<MediaFile[]> {
  return get<PageResponse<MediaFile>>('/media', { page: 1, pageSize }).then((r) => r.records)
}