import type { WeatherCode } from '@/shared/types/weather'
import { ApiError, del, get, put } from '@/shared/api/http'
import { mockApiEnabled } from '@/shared/api/config'

export const cloudDiaryAvailable = !mockApiEnabled

export interface DiaryDraftFields {
  title: string
  content: string
  recordDate: string
  weatherCode?: WeatherCode | null
  stageId: string | null
  mediaIds: string[]
  baseVersion: number | null
}

export interface DiaryDraftSnapshot {
  revision: number
  fields?: DiaryDraftFields | null
}

export interface DiaryDraftSummary {
  key: string
  revision: number
  title: string
  recordDate: string
  updatedAt: string
}

const quiet = { quiet: true }
const path = (key: string) => '/diary-drafts/' + encodeURIComponent(key)
export const diaryDraftApi = {
  list: () => get<DiaryDraftSummary[]>('/diary-drafts', undefined, quiet),
  get: (key: string) => get<DiaryDraftSnapshot>(path(key), undefined, { ...quiet, timeout: 5000 }),
  save: (key: string, expectedRevision: number, fields: DiaryDraftFields) =>
    put<DiaryDraftSnapshot>(path(key), { expectedRevision, fields }, quiet),
  discard: (key: string, revision: number) => del<DiaryDraftSnapshot>(path(key) + '?expectedRevision=' + revision, quiet),
}

export function isCloudDraftConflict(cause: unknown) {
  return cause instanceof ApiError && cause.code === 40907
}
