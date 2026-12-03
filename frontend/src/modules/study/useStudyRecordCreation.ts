import { useRecordCreation } from '@/shared/composables/useRecordCreation'
import { studyApi } from './api/study.api'

export function useStudyRecordCreation(draftKey: string) {
  return useRecordCreation(draftKey, studyApi.create, request =>
    typeof request.content === 'string' && typeof request.studyDate === 'string'
    && [request.title, request.understanding, request.questions, request.noteId, request.stageId].every(value => value == null || typeof value === 'string'), 40906)
}
