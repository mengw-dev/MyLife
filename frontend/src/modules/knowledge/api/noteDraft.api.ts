import { mockApiEnabled } from '@/shared/api/config'
import { ApiError, del, get, put } from '@/shared/api/http'
import type { CloudDraftSnapshot } from '@/shared/composables/useCloudDraft'

export const cloudNoteAvailable = !mockApiEnabled

export interface NoteDraftFields {
  title: string
  contentMarkdown: string
  categoryId?: string | null
  mediaIds: string[]
  baseVersion?: number | null
}

export interface NoteDraftSummary {
  key: string
  revision: number
  title: string
  updatedAt: string
}

const base = '/knowledge/note-drafts'
const path = (key: string) => `${base}/${encodeURIComponent(key)}`
const quiet = { quiet: true }

export const noteDraftApi = {
  list: () => get<NoteDraftSummary[]>(base, undefined, quiet),
  get: (key: string) => get<CloudDraftSnapshot<NoteDraftFields>>(path(key), undefined, { ...quiet, timeout: 5000 }),
  save: (key: string, expectedRevision: number, fields: NoteDraftFields) =>
    put<CloudDraftSnapshot<NoteDraftFields>>(path(key), { expectedRevision, fields }, quiet),
  discard: (key: string, revision: number) =>
    del<CloudDraftSnapshot<NoteDraftFields>>(`${path(key)}?expectedRevision=${revision}`, quiet),
}

export function isNoteDraftConflict(cause: unknown) {
  return cause instanceof ApiError && cause.code === 40907
}
