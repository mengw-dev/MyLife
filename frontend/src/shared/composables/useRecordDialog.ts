import { onScopeDispose, ref } from 'vue'
import { ElMessageBox } from 'element-plus'
import { useUnsavedGuard } from './useUnsavedGuard'

export function useRecordDialog<T>(
  read: (id: string) => Promise<T>,
  open: (record: T) => void,
  isOpen: () => boolean,
  busy: () => boolean,
  uncertain: () => boolean,
) {
  const dirty = ref(false)
  const opening = ref(false)
  const openFailed = ref(false)
  let confirming = false
  let active = true
  onScopeDispose(() => { active = false })

  useUnsavedGuard(() => isOpen() && (busy() || dirty.value))

  async function confirmDiscard() {
    if (!isOpen() || busy() || confirming) return false
    if (uncertain() || !dirty.value) return true
    confirming = true
    try {
      await ElMessageBox.confirm('放弃这次未保存的修改？', '关闭编辑', {
        confirmButtonText: '放弃修改', cancelButtonText: '继续写', type: 'warning',
      })
      return active && isOpen() && !busy()
    } catch { return false }
    finally { confirming = false }
  }

  // 详情与列表并行加载；列表成功不能掩盖详情失败，重试也不能覆盖已打开的表单。
  async function openLinkedRecord(id: unknown) {
    if (typeof id !== 'string' || !id || isOpen() || opening.value) return
    opening.value = true
    openFailed.value = false
    try {
      const record = await read(id)
      if (active && !isOpen()) open(record)
    } catch {
      if (active && !isOpen()) openFailed.value = true
    } finally {
      opening.value = false
    }
  }

  return { dirty, opening, openFailed, confirmDiscard, openLinkedRecord }
}
