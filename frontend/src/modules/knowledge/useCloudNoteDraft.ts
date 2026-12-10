import { cloudDraftKeyPattern, useCloudDraft } from '@/shared/composables/useCloudDraft'
import { cloudNoteAvailable, isNoteDraftConflict, noteDraftApi, type NoteDraftFields } from './api/noteDraft.api'

function sameFields(a?: NoteDraftFields | null, b?: NoteDraftFields | null) {
  return !a || !b ? !a && !b : a.title === b.title && a.contentMarkdown === b.contentMarkdown
    && (a.categoryId ?? null) === (b.categoryId ?? null) && (a.baseVersion ?? null) === (b.baseVersion ?? null)
    && a.mediaIds.join(',') === b.mediaIds.join(',')
}

export function useCloudNoteDraft(key: string, localKey: string) {
  return useCloudDraft<NoteDraftFields>({
    key, localKey,
    available: cloudNoteAvailable && cloudDraftKeyPattern.test(key),
    gateway: noteDraftApi,
    equals: sameFields,
    valid: fields => fields.title.length <= 200 && fields.contentMarkdown.length <= 100000,
    forCopy: fields => ({ ...fields, baseVersion: null }),
    isConflict: isNoteDraftConflict,
  })
}
