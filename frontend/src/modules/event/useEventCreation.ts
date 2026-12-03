import { useRecordCreation } from '@/shared/composables/useRecordCreation'
import { eventApi } from './api/event.api'

export function useEventCreation(draftKey: string) {
  return useRecordCreation(draftKey, eventApi.create, request =>
    typeof request.title === 'string' && typeof request.eventDate === 'string'
    && [request.description, request.stageId, request.diaryId].every(value => value == null || typeof value === 'string')
    && (request.mediaIds == null || (Array.isArray(request.mediaIds) && request.mediaIds.every(id => typeof id === 'string'))), 40906)
}
