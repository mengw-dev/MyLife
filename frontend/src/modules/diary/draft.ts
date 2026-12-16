import { isWeatherCode } from '@/shared/types/weather'
import type { DiaryFormInitialValues } from './types/diary-form'

import { noteDraftPrefix } from '@/modules/knowledge/noteDraft'
import { recordDraftPrefix } from '@/shared/composables/useRecordDraft'

const prefix = 'mylife.diaryDraft.'
export function draftKey(userId: string, record: string) { return prefix + userId + '.' + record }
const draftPrefixes = [prefix, recordDraftPrefix, noteDraftPrefix]
export function clearSessionDraftsAndPositions(keepDraftsFor?: string) {
  try {
    for (const key of Object.keys(sessionStorage)) {
      if (keepDraftsFor && draftPrefixes.some(start => key.startsWith(start + keepDraftsFor + '.'))) continue
      if ([...draftPrefixes, 'mylife.library.', 'mylife.searchPosition.', 'mylife.listVisit.', 'mylife.lastMemory.', 'mylife.coverSeen.'].some(start => key.startsWith(start))) {
        sessionStorage.removeItem(key)
      }
    }
  }
  catch { /* Storage may be disabled. */ }
}
export function forgetDraft(key: string) {
  try { sessionStorage.removeItem(key) } catch { /* No persistent storage. */ }
}
export type WrittenFields = Pick<DiaryFormInitialValues, 'title' | 'content' | 'recordDate' | 'mediaIds'>
  & Partial<Pick<DiaryFormInitialValues, 'stageId' | 'weatherCode'>>
  & { expectedVersion?: number | null; removeIllustration?: boolean }
export function readDraft(key: string): WrittenFields | undefined {
  try {
    const row = JSON.parse(sessionStorage.getItem(key) || 'null')
    if (row && typeof row.title === 'string' && typeof row.content === 'string' && typeof row.recordDate === 'string'
        && Array.isArray(row.mediaIds) && row.mediaIds.every((v: unknown) => typeof v === 'string')) {
      return {
        ...(row.weatherCode === null || isWeatherCode(row.weatherCode) ? { weatherCode: row.weatherCode } : {}),
        title: row.title, content: row.content, recordDate: row.recordDate, mediaIds: row.mediaIds,
        ...(row.removeIllustration === true ? { removeIllustration: true } : {}),
        ...(typeof row.stageId === 'string' ? { stageId: row.stageId } : {}),
        ...(Number.isSafeInteger(row.expectedVersion) && row.expectedVersion >= 0
          ? { expectedVersion: row.expectedVersion } : {}),
      }
    }
  } catch { /* Invalid draft or unavailable storage. */ }
}
export function keepDraft(key: string, value: WrittenFields) {
  try {
    const { title, content, recordDate, mediaIds, stageId, weatherCode, expectedVersion, removeIllustration } = value
    sessionStorage.setItem(key, JSON.stringify({ title, content, recordDate, mediaIds, stageId, weatherCode, expectedVersion, removeIllustration }))
    return true
  } catch { return false }
}
