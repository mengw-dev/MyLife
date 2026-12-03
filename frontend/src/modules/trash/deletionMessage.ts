import { useAuthStore } from '@/stores/auth'

export function deletionMessage(title: string) {
  return useAuthStore().user?.trial
    ? '从本次体验中删除「' + title + '」？'
    : '将「' + title + '」移到最近删除？30 天内可以恢复。'
}
