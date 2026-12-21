import { computed, nextTick, ref, shallowRef, watch, type Ref } from 'vue'
import { useRoute } from 'vue-router'
import { useAuthStore } from '@/stores/auth'
import { useResource } from '@/shared/composables/useResource'
import { readPageNumber } from '@/shared/utils/pagination'
import { useTimelineStore } from '@/modules/timeline/stores/timeline'
import type { SearchScope } from '@/modules/search/scope'
import { readCatalogWindow, recentBatches } from './catalogWindow'
import { readLibrary, type LibraryItem } from './library'

export function useLibraryRows(list: Ref<HTMLElement | undefined>, catalog: Ref<boolean>, page: Ref<number>,
  keyword: Ref<string>, type: Ref<string>, chapter: Ref<{ from: string; to: string } | undefined>, scope: Ref<SearchScope | undefined>) {
  const route = useRoute(), auth = useAuthStore(), timeline = useTimelineStore()
  const closedMonths = ref(new Set<string>())
  const reload = ref(0)
  const batches = computed(() => {
    void reload.value
    const generation = auth.generation, revision = timeline.revision
    const q = keyword.value, types = type.value, month = chapter.value, range = scope.value
    return recentBatches(n => {
      if (generation !== auth.generation || revision !== timeline.revision) return Promise.reject(new Error('目录已更新'))
      return readLibrary(q, types, n, month, range)
    })
  })
  const until = computed(() => readPageNumber(route.query.until, 0))
  const position = computed(() => until.value || readPageNumber(route.query.at, 0)
    || (route.query.page || route.query.item || route.query.cursor || route.query.locate ? undefined : 1))
  const backward = computed(() => !!until.value || (!position.value && page.value === 1))
  const { data, loading, error } = useResource(async () => {
    const read = batches.value
    if (!catalog.value) return { ...await read(page.value), offset: 0 }
    // 每天至少占一行。预留两面的容量，窗口变宽时也能继续排版。
    const days = 2 * Math.ceil(window.innerHeight / 38)
    return readCatalogWindow(read, page.value, position.value, backward.value, days)
  })
  const retry = () => { reload.value++ }

  const extra = shallowRef<LibraryItem[]>([])
  const rows = computed(() => {
    const records = data.value?.records ?? []
    return extra.value.length ? records.concat(extra.value) : records
  })
  const lastPage = computed(() => page.value + Math.ceil(extra.value.length / (data.value?.pageSize || 1)))
  const moreError = ref(false)
  const moreRetry = ref(0)
  watch(data, () => { extra.value = []; moreError.value = false }, { flush: 'sync' })
  watch([keyword, type, scope, chapter], () => closedMonths.value.clear())

  // 简洁版按月收起后，继续取后面的批次，直到目录填满或已到末尾。
  watch([list, data, catalog, () => [...closedMonths.value], moreRetry], async (_, __, cleanup) => {
    const el = list.value, result = data.value
    if (!el || catalog.value || !result?.records.length || !closedMonths.value.size) return
    let active = true
    cleanup(() => { active = false })
    moreError.value = false
    await nextTick()
    try {
      while (active && el.clientHeight && lastPage.value < result.pages) {
        const height = el.clientHeight
        const bounded = getComputedStyle(el).overflowY === 'auto'
        // 以月份实际占高为准，忽略滚动容器的粘性标题和底部渐变。
        const occupied = Array.from(el.querySelectorAll<HTMLElement>('.month'))
          .reduce((sum, month) => sum + month.offsetHeight, 0)
        if (occupied >= (bounded ? height : window.innerHeight * .65)) break
        const part = await batches.value(lastPage.value + 1)
        if (!active || result !== data.value) return
        if (part.total !== result.total || !part.records.length) throw new Error('目录有变动')
        extra.value = extra.value.concat(part.records)
        await nextTick()
      }
    } catch {
      if (active) moreError.value = true
    }
  }, { flush: 'post' })
  return { rows, data, loading, error, retry, backward, closedMonths, lastPage, moreError, moreRetry }
}
