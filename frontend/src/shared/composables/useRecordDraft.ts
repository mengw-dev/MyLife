import { ref, watch, type Ref } from 'vue'

export const recordDraftPrefix = 'mylife.recordDraft.'

export function recordDraftKey(userId: string, type: 'study' | 'event', id: string | undefined, date: string) {
  return recordDraftPrefix + [userId, type, id ? 'edit.' + id : 'new.' + date].join('.')
}

export function forgetRecordDraft(key: string) {
  try { sessionStorage.removeItem(key) } catch { /* 当前标签页可能禁用存储。 */ }
}

// 仅从存储恢复表单声明的字段，保持关联 ID 的字符串类型与照片顺序。
export function useRecordDraft(key: string, fields: Record<string, string | string[]>, expectedVersion?: Ref<number | null>) {
  const baseline = JSON.stringify(fields)
  const notice = ref('')
  try {
    const saved = JSON.parse(sessionStorage.getItem(key) ?? 'null')
    if (saved && Object.entries(fields).every(([name, value]) => Array.isArray(value)
      ? Array.isArray(saved[name]) && saved[name].every((id: unknown) => typeof id === 'string')
      : typeof saved[name] === 'string')) {
      if (expectedVersion) expectedVersion.value = Number.isSafeInteger(saved.expectedVersion) ? saved.expectedVersion : null
      for (const name of Object.keys(fields)) fields[name] = saved[name]
      notice.value = '已恢复本标签页草稿'
    }
  } catch { /* 忽略不可读取的草稿。 */ }
  watch([() => JSON.stringify(fields), () => expectedVersion?.value], ([value]) => {
    if (value === baseline) {
      forgetRecordDraft(key)
      notice.value = ''
      return
    }
    try {
      sessionStorage.setItem(key, JSON.stringify({ ...fields, expectedVersion: expectedVersion?.value }))
      notice.value = '草稿已在本标签页保留'
    } catch {
      notice.value = '草稿仅在当前页面，刷新前请先复制内容。'
    }
  }, { flush: 'sync' })
  return notice
}
