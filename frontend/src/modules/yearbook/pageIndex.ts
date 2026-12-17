import { computed, watch } from 'vue'
import { defineStore } from 'pinia'
import { useAuthStore } from '@/stores/auth'
import { get } from '@/shared/api/http'
import { useResource } from '@/shared/composables/useResource'
import { useTimelineStore } from '@/modules/timeline/stores/timeline'

interface PageIndex {
  dates: string[]
  matchingDates: string[] | null
}
type Scope = { types?: string; stageId?: string }

// 相邻日期共用一次索引。只保留最近的筛选，账号或记录变化时同步丢弃在途引用。
const useIndexRequests = defineStore('yearbook-index', () => {
  const auth = useAuthStore()
  const timeline = useTimelineStore()
  let last: { key: string; expires: number; request: Promise<PageIndex> } | undefined
  watch([() => auth.generation, () => timeline.revision], () => { last = undefined }, { flush: 'sync' })
  function read(scope: Scope) {
    const key = JSON.stringify([scope.types || '', scope.stageId || ''])
    if (last?.key === key && last.expires > Date.now()) return last.request
    const request = get<PageIndex>('/timeline/page-index', scope, { quiet: true })
    last = { key, request, expires: Date.now() + 60000 }
    void request.catch(() => { if (last?.request === request) last = undefined })
    return request
  }
  return { read }
})

// 只请求去重后的日期，筛选改变翻阅顺序，不改变书页编号。同一会话内最多复用一分钟。
export function usePageIndex(scope: () => Scope = () => ({}), enabled: () => boolean = () => true) {
  const timeline = useTimelineStore()
  const auth = useAuthStore()
  const requests = useIndexRequests()
  const { data, error, loading, retry } = useResource(async () => {
    void auth.generation
    void timeline.revision
    if (!enabled()) return
    return requests.read(scope())
  })
  const dates = computed(() => data.value?.dates ?? [])
  const matchingDates = computed(() => data.value?.matchingDates ?? dates.value)
  const numbers = computed(() => new Map(dates.value.map((date, i) => [date, i + 1])))
  const pageOf = (date: string) => numbers.value.get(date) ?? 0
  return { dates, matchingDates, pageOf, error, loading, retry }
}
