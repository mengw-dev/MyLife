export type EntryType = 'diary' | 'study' | 'event'
export const ENTRY_TYPES: EntryType[] = ['diary', 'study', 'event']
export const ENTRY_LABELS: Record<EntryType, string> = { diary: '生活日记', study: '学习记录', event: '重要事件' }
