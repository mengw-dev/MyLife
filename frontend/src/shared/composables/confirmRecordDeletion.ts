import { ElMessageBox } from 'element-plus'
import { useAuthStore } from '@/stores/auth'

export function confirmRecordDeletion(title: string, heading: string) {
  const trial = useAuthStore().user?.trial
  const message = trial
    ? `从本次体验中删除「${title}」？`
    : `将「${title}」移到最近删除？30 天内可以恢复。`

  return ElMessageBox.confirm(message, heading, {
    type: 'warning',
    confirmButtonText: trial ? '从体验中删除' : '移到最近删除',
    confirmButtonClass: 'danger-confirm',
    cancelButtonText: '取消',
  })
}
