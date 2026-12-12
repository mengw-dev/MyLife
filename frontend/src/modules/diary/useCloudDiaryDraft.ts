import { cloudDraftKeyPattern, useCloudDraft } from '@/shared/composables/useCloudDraft'
import { validDateKey } from '@/shared/utils/date'
import { cloudDiaryAvailable, diaryDraftApi, isCloudDraftConflict, type DiaryDraftFields } from './api/diaryDraft.api'

function sameFields(a?: DiaryDraftFields | null, b?: DiaryDraftFields | null) {
  return !a || !b ? !a && !b : a.title === b.title && a.content === b.content && a.recordDate === b.recordDate
    && (a.weatherCode ?? null) === (b.weatherCode ?? null)
    && (a.stageId ?? null) === (b.stageId ?? null) && (a.baseVersion ?? null) === (b.baseVersion ?? null)
    && a.mediaIds.join(',') === b.mediaIds.join(',')
}

export function useCloudDiaryDraft(key: string, localKey: string) {
  return useCloudDraft<DiaryDraftFields>({
    key, localKey,
    available: cloudDiaryAvailable && cloudDraftKeyPattern.test(key),
    gateway: diaryDraftApi,
    equals: sameFields,
    valid: fields => validDateKey(fields.recordDate),
    forCopy: fields => ({ ...fields, baseVersion: null }),
    isConflict: isCloudDraftConflict,
  })
}
