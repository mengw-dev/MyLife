import type { TimelineDraft } from '@/stores/preview'
import { validDateKey } from '@/shared/utils/date'

export function diaryChanges(draft: TimelineDraft | null) {
  if (draft?.kind !== 'diary' || !draft.date || !validDateKey(draft.date)) return []
  if (draft.mode === 'create') return [{ date: draft.date, change: 1 }]
  if (!draft.originDate || draft.originDate === draft.date) return [{ date: draft.date, change: 0 }]
  return [{ date: draft.originDate, change: -1 }, { date: draft.date, change: 1 }]
}

export function diaryDelta(draft: TimelineDraft | null, prefix: string) {
  return diaryChanges(draft).filter(item => item.date.startsWith(prefix))
    .reduce((sum, item) => sum + item.change, 0)
}
