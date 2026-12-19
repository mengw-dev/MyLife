import { del, get, put } from '@/shared/api/http'
import type { EntryType } from '@/modules/timeline/types/timeline'

export interface Cover {
  title: string
  dedicationTitle: string
  dedication: string
  version: number
}
export interface CoverDetail {
  cover: Cover
  firstYear: number | null
  lastYear: number | null
}
export interface Bookmark {
  type: EntryType
  id: string
  date: string
  title: string | null
}
export interface Afterthought {
  id: string
  writtenOn: string
  content: string
}
export interface CoverSaveRequest {
  title: string
  dedicationTitle: string
  dedication: string
  expectedVersion: number
}

const quiet = { quiet: true }
const notes = (id: string) => `/yearbook/diaries/${id}/afterthoughts`

export const yearbookApi = {
  cover: () => get<CoverDetail>('/yearbook/cover', undefined, quiet),
  saveCover: (data: CoverSaveRequest) => put<Cover>('/yearbook/cover', data, quiet),
  memories: (random: boolean, previous?: string) =>
    get<string[]>('/yearbook/memories', { random, previous }, quiet),
  photoEntries: (id: string) => get<Bookmark[]>(`/yearbook/photos/${id}/entries`, undefined, quiet),
  bookmarks: () => get<Bookmark[]>('/yearbook/bookmarks', undefined, quiet),
  fold: (type: EntryType, id: string, folded: boolean) =>
    put<void>(`/yearbook/bookmarks/${type}/${id}`, undefined, { params: { folded }, ...quiet }),
  afterthoughts: (id: string) => get<Afterthought[]>(notes(id), undefined, quiet),
  append: (id: string, key: string, content: string) =>
    put<Afterthought[]>(`${notes(id)}/${key}`, { content }, quiet),
  remove: (id: string, noteId: string) => del<void>(`${notes(id)}/${noteId}`, quiet),
}
