/** 学习记录表单初值（noteId/stageId 空字符串表示未选择） */
export interface StudyRecordFormInitialValues {
  id?: string
  createdAt?: string
  version?: number
  title: string
  content: string
  understanding: string
  questions: string
  studyDate: string
  noteId: string
  stageId: string
}
