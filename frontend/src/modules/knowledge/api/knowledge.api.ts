import { ApiError, get, postForId, put, del } from '@/shared/api/http'
import type { KnowledgeCategory, KnowledgeNote, StudyRecord } from '@/shared/types/entities'
import type { PageResponse } from '@/shared/types/http'

/** 分类新建/修改请求体 */
export interface KnowledgeCategorySaveRequest {
  name: string
  parentId?: string | null
  sortOrder?: number
}

/** 笔记新建/修改请求体 */
export interface KnowledgeNoteSaveRequest {
  title: string
  contentMarkdown: string
  categoryId: string
  mediaIds?: string[]
}

export interface KnowledgeNoteUpdateRequest extends KnowledgeNoteSaveRequest {
  expectedVersion: number
}

function noteDraftHeaders(revision?: number, key?: string) {
  if (revision === undefined) return undefined
  return { headers: { 'X-Note-Draft-Revision': String(revision), ...(key ? { 'X-Note-Draft-Key': key } : {}) } }
}

export function isNoteVersionConflict(cause: unknown): boolean {
  return cause instanceof ApiError && cause.code === 40903
}

/** 笔记分页查询参数 */
export interface NoteQuery {
  page: number
  pageSize: number
  keyword?: string
  categoryId?: string
}

export type KnowledgeNoteOption = Pick<KnowledgeNote, 'id' | 'createdAt' | 'title'>

const BASE = '/knowledge'

export const knowledgeApi = {
  /** 分类树 */
  getCategoryTree: () => get<KnowledgeCategory[]>(`${BASE}/categories`),
  /** 新建分类 → {id} */
  createCategory: (payload: KnowledgeCategorySaveRequest) => postForId(`${BASE}/categories`, payload),
  /** 修改分类 */
  updateCategory: (id: string, payload: KnowledgeCategorySaveRequest) => put<null>(`${BASE}/categories/${id}`, payload),
  /** 删除分类 */
  deleteCategory: (id: string) => del<null>(`${BASE}/categories/${id}`),

  /** 笔记分页列表 */
  listNotes: (params: NoteQuery) => get<PageResponse<KnowledgeNote>>(`${BASE}/notes`, params, { quiet: true }),
  listOptions: (params: Pick<NoteQuery, 'page' | 'pageSize' | 'keyword'> & { id?: string }) =>
    get<PageResponse<KnowledgeNoteOption>>(`${BASE}/notes/options`, params, { quiet: true }),
  /** 新建笔记 → {id} */
  createNote: (payload: KnowledgeNoteSaveRequest, revision?: number, key?: string) =>
    postForId(`${BASE}/notes`, payload, noteDraftHeaders(revision, key)),
  /** 笔记详情 */
  getNote: (id: string) => get<KnowledgeNote>(`${BASE}/notes/${id}`),
  /** 修改笔记 */
  updateNote: (id: string, payload: KnowledgeNoteUpdateRequest, revision?: number) =>
    put<null>(`${BASE}/notes/${id}`, payload, noteDraftHeaders(revision)),
  /** 删除笔记 */
  deleteNote: (id: string, expectedVersion?: number) =>
    del<null>(`${BASE}/notes/${id}`, { params: { expectedVersion } }),
  /** 笔记关联的学习记录 */
  listStudyRecords: (noteId: string, page = 1, pageSize = 20) =>
    get<StudyRecord[]>(`${BASE}/notes/${noteId}/study-records`, { page, pageSize }),
}
