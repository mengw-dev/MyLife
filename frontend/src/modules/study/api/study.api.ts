import { get, post, put, del } from '@/shared/api/http'
import type { KnowledgeNote, StudyRecord } from '@/shared/types/entities'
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

export const studyApi = {
  list: (query: StudyRecordQuery) => get<PageResponse<StudyRecord>>('/study-records', query, { quiet: true }),
  get: (id: string) => get<StudyRecord>(`/study-records/${id}`),
  create: (payload: StudyRecordSaveRequest, requestKey: string) =>
    post<{ id: string }>('/study-records', payload, { headers: { 'Idempotency-Key': requestKey } }),
  update: (id: string, payload: StudyRecordSaveRequest) => put<null>(`/study-records/${id}`, payload),
  remove: (id: string) => del<null>(`/study-records/${id}`),
}

/** 关联笔记选项：取知识笔记第一页（供学习记录下拉使用） */
export function fetchNoteOptions(pageSize = 100): Promise<KnowledgeNote[]> {
  return get<PageResponse<KnowledgeNote>>('/knowledge/notes', { page: 1, pageSize }).then((r) => r.records)
}