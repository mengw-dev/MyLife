import { ref } from 'vue'
import { useResource } from '@/shared/composables/useResource'
import { todayKey } from '@/shared/utils/date'
import { dayNumber } from '@/modules/timeline/utils/journeyTime'
import { useTimelineStore } from '@/modules/timeline/stores/timeline'
import { useAuthStore } from '@/stores/auth'
import { yearbookApi } from './api/yearbook.api'

export function elapsedDays(date: string, end = todayKey()) {
  const days = dayNumber(end) - dayNumber(date)
  return days > 0 ? days : 0
}

// 各页面只保留自身生命周期内的数据，跨组件只广播变动序号。
const bookmarkRevision = ref(0)
export function refreshBookmarks() {
  bookmarkRevision.value++
}
export function useBookmarks() {
  const auth = useAuthStore()
  const timeline = useTimelineStore()
  return useResource(() => {
    void auth.generation
    void timeline.revision
    void bookmarkRevision.value
    return yearbookApi.bookmarks()
  })
}
