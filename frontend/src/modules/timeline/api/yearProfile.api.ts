import { diaryApi } from '@/modules/diary/api/diary.api'
import { eventApi } from '@/modules/event/api/event.api'
import { mediaApi } from '@/modules/media/api/media.api'
import { del, get, put } from '@/shared/api/http'
import type { YearHighlight, YearProfile } from '@/shared/types/entities'

// 首次编辑时没有持久化行，接口可省略 ID、时间戳和其他空值；不放宽列表与保存响应。
export type YearProfileForEditing = Pick<YearProfile, 'year'> & Partial<Omit<YearProfile, 'year'>>

interface YearProfileSaveRequest {
  title: string | null
  summary: string | null
  coverMediaId: string | null
  expectedVersion: number
  highlights?: Pick<YearHighlight, 'type' | 'id'>[]
}

const base = '/year-profiles'
const quiet = { quiet: true }

export const yearProfileApi = {
  list: () => get<YearProfile[]>(base, undefined, quiet),
  read: (year: number) => get<YearProfileForEditing>(`${base}/${year}`, undefined, quiet),
  save: (year: number, request: YearProfileSaveRequest) => put<YearProfile>(`${base}/${year}`, request, quiet),
  remove: (year: number, revision: number) => del(`${base}/${year}?expectedVersion=${revision}`),
}

export async function fetchYearHighlightCandidates(year: number, type: YearHighlight['type'], page: number, pageSize: number) {
  const period = { from: `${year}-01-01`, to: `${year}-12-31`, page, pageSize }
  if (type === 'diary') {
    const result = await diaryApi.list(period)
    return { ...result, records: result.records.map(row => ({ type, id: row.id, title: row.title, date: row.recordDate })) }
  }
  if (type === 'event') {
    const result = await eventApi.list(period)
    return { ...result, records: result.records.map(row => ({ type, id: row.id, title: row.title, date: row.eventDate })) }
  }
  const result = await mediaApi.list(page, pageSize)
  return { ...result, records: result.records.map(row => ({ type, id: row.id, title: row.description || row.originalName, date: row.takenDate })) }
}
