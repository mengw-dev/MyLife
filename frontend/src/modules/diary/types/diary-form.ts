import type { DiarySaveRequest, DiaryUpdateRequest } from '../api/diary.api'

/** 日记表单初值（stageId 空字符串表示未选择） */
export interface DiaryFormInitialValues {
  id?: string
  createdAt?: string
  version?: number
  title: string
  content: string
  recordDate: string
  stageId: string
  mediaIds: string[]
}

export type DiaryFormSubmission =
  | { mode: 'create'; request: DiarySaveRequest }
  | { mode: 'edit'; request: DiaryUpdateRequest }
