import type { EventSaveRequest, EventUpdateRequest } from '../api/event.api'

export type EventFormSubmission =
  | { mode: 'create'; request: EventSaveRequest }
  | { mode: 'edit'; request: EventUpdateRequest }

/** 重要事件表单初值（stageId/diaryId 空字符串表示未选择） */
export interface EventFormInitialValues {
  id?: string
  createdAt?: string
  version?: number
  title: string
  eventDate: string
  description: string
  stageId: string
  diaryId: string
  mediaIds: string[]
}
