import { useRecordCreation } from '@/shared/composables/useRecordCreation'
import { diaryApi } from './api/diary.api'

export function useDiaryCreation(draftKey: string, publishRevision?: () => number | undefined, requestKey?: string) {
  return useRecordCreation(draftKey, (payload: Parameters<typeof diaryApi.create>[0], id) =>
    diaryApi.create(payload, id, id === requestKey ? publishRevision?.() : undefined), request =>
    typeof request.title === 'string' && typeof request.content === 'string' && typeof request.recordDate === 'string'
    && Array.isArray(request.mediaIds) && request.mediaIds.every(id => typeof id === 'string')
    && (request.stageId == null || typeof request.stageId === 'string'), 40904, requestKey)
}
