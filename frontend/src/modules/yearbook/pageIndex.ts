import { computed } from 'vue'
import { useAuthStore } from '@/stores/auth'
import { get } from '@/shared/api/http'
import { useResource } from '@/shared/composables/useResource'
import { useTimelineStore } from '@/modules/timeline/stores/timeline'

interface PageIndex {
  dates: string[]
  matchingDates: string[] | null
}
type Scope = { types?: string; stageId?: string }

// 只请求去重后的日期，筛选改变翻阅顺序，不改变书页编号。生命周期以本次访问为限。
export function usePageIndex(scope: () => Scope = () => ({}), enabled: () => boolean = () => true) {
  const timeline = useTimelineStore()
  const auth = useAuthStore()
  const { data, error, loading, retry } = useResource(async () => {
    void auth.generation
    void timeline.revision
    if (!enabled()) return
    return get<PageIndex>('/timeline/page-index', scope(), { quiet: true })
  })
  const dates = computed(() => data.value?.dates ?? [])
  const matchingDates = computed(() => data.value?.matchingDates ?? dates.value)
  const numbers = computed(() => new Map(dates.value.map((date, i) => [date, i + 1])))
  const pageOf = (date: string) => numbers.value.get(date) ?? 0
  return { dates, matchingDates, pageOf, error, loading, retry }
}
