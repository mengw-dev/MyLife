import { defineStore } from 'pinia'

/** 时间线可预览的草稿（按记录类型区分） */
export interface TimelineDraft {
  kind: 'diary' | 'study' | 'event' | 'stage'
  /** 编辑已有记录时为该记录 id（用于在旧位置保留“原始记录”示意） */
  id?: string
  mode: 'create' | 'edit'
  /** 草稿将要归属的日期（diary→recordDate / study→studyDate / event→eventDate） */
  date?: string
  /** 保留原日期，用于展示尚未提交的改期。 */
  originDate?: string
  startDate?: string
  endDate?: string | null
  title?: string
  content?: string
  mediaIds?: string[]
  /** 用户临时选取的人生阶段 id */
  stageId?: string | null
}

interface PreviewState {
  draft: TimelineDraft | null
  saving: boolean
}

export const usePreviewStore = defineStore('preview', {
  state: (): PreviewState => ({
    draft: null,
    saving: false,
  }),

  getters: {
    hasDraft: (state) => state.draft !== null,
  },

  actions: {
    /** 表单变更 → 立即更新本地预览（不请求后端） */
    setDraft(draft: TimelineDraft | null) {
      this.draft = draft
      if (draft && this.saving) this.saving = false
    },

    markSaving() {
      this.saving = true
    },

    /** 提交后由调用方刷新时间线。 */
    commit() {
      this.draft = null
      this.saving = false
    },

    discard() {
      this.draft = null
      this.saving = false
    },
  },
})
