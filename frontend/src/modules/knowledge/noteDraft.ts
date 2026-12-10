import type { KnowledgeNoteUpdateRequest } from './api/knowledge.api'

export const noteDraftPrefix = 'mylife.noteDraft.'
export type NoteEditDraft = Omit<Required<KnowledgeNoteUpdateRequest>, 'expectedVersion'> & { expectedVersion: number | null }

export function readNoteDraft(key: string): NoteEditDraft | undefined {
  try {
    const draft = JSON.parse(sessionStorage.getItem(key) ?? 'null')
    if (draft && typeof draft.title === 'string' && typeof draft.categoryId === 'string'
      && typeof draft.contentMarkdown === 'string' && Array.isArray(draft.mediaIds)
      && draft.mediaIds.every((id: unknown) => typeof id === 'string')
      && (draft.expectedVersion === null || (Number.isSafeInteger(draft.expectedVersion) && draft.expectedVersion >= 0))) {
      return draft
    }
  } catch { /* 存储不可用或草稿损坏时仍可打开编辑器。 */ }
}

export function storeNoteDraft(key: string, draft: NoteEditDraft | null): boolean {
  try {
    if (draft) sessionStorage.setItem(key, JSON.stringify(draft))
    else sessionStorage.removeItem(key)
    return true
  } catch {
    return false
  }
}
