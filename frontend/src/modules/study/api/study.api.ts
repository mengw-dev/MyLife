import { get, postForId, put, del } from '@/shared/api/http'
import type { StudyRecord } from '@/shared/types/entities'
import type { PageResponse } from '@/shared/types/http'

export interface StudyRecordQuery {
  page?: number
  pageSize?: number
  from?: string
  to?: string
  noteId?: string
  stageId?: string
  keyword?: string
}

export interface StudyRecordSaveRequest {
  expectedVersion?: number
  title?: string | null
  content: string
  understanding?: string | null
  questions?: string | null
  studyDate: string
  noteId?: string | null
  stageId?: string | null
}

export interface StudyRecordUpdateRequest extends StudyRecordSaveRequest {
  expectedVersion: number
}

export const studyApi = {
  list: (query: StudyRecordQuery) => get<PageResponse<StudyRecord>>('/study-records', query, { quiet: true }),
  get: (id: string) => get<StudyRecord>(`/study-records/${id}`),
  create: (payload: StudyRecordSaveRequest, requestKey: string) =>
    postForId('/study-records', payload, { headers: { 'Idempotency-Key': requestKey } }),
  update: (id: string, payload: StudyRecordUpdateRequest) => put<null>(`/study-records/${id}`, payload),
  remove: (id: string, expectedVersion?: number) =>
    del<null>(`/study-records/${id}`, { params: { expectedVersion } }),
}
