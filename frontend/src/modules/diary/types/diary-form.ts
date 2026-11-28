/** 日记表单初值（stageId 空字符串表示未选择） */
export interface DiaryFormInitialValues {
  id?: string
  title: string
  content: string
  recordDate: string
  stageId: string
  mediaIds: string[]
}
