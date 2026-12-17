import type { Ref } from 'vue'
import { useRouter } from 'vue-router'
import { useAuthStore } from '@/stores/auth'
import { useTimeline } from '@/modules/timeline/composables/useTimeline'
import { bindBookPages, requestCover } from './turnState'

export function useDayTurns(surface: Ref<HTMLElement | undefined>, current: () => number, dates: () => string[]) {
  const router = useRouter()
  const auth = useAuthStore()
  const timeline = useTimeline()
  bindBookPages(dates)
  let closing = false
  async function closeBook() {
    if (closing || !surface.value) return
    closing = true
    const date = dates()[current() - 1] ?? String(router.currentRoute.value.params.date)
    // 返回长卷恢复来时镜头；主动合书则把书签留在实际读到的那一日。
    const source = router.resolve(timeline.returnLink(date))
    const dayScale = Number(source.query.scale)
    const destination = router.resolve({
      path: '/timeline/year/' + date.slice(0, 4) + '/month/' + Number(date.slice(5, 7)),
      query: { ...timeline.filterQuery(), center: date, scale: String(dayScale >= 32 ? dayScale : 65),
        offset: source.query.center === date ? source.query.offset : undefined },
    }).fullPath
    const cancel = requestCover(destination, auth.generation)
    try {
      if (await router.replace(destination)) cancel()
    } catch (error) {
      cancel()
      throw error
    } finally {
      closing = false
    }
  }
  return { closeBook }
}
