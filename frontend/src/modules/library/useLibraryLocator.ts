import { findSearchPage } from '@/modules/search/composables/findSearchPage'
import type { SearchScope } from '@/modules/search/scope'
import { watch, type Ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { ApiError } from '@/shared/api/http'
import { useAuthStore } from '@/stores/auth'
import { fetchEntry } from '@/modules/timeline/api/timeline.api'
import { scopedParams, itemKey, readLibraryTarget, libraryPageSize, readLibraryPosition, readLibrary, type LibraryItem } from './library'

// 折页深链、改期或返回时页码可能已经改变。仅在标识不在本页时定位；
// 日期只用来缩小候选范围，同日跨批也须核对类型和原始 ID。
export function useLibraryLocator(rows: Ref<LibraryItem[]>, restored: Ref<string | undefined>,
  ready: () => boolean, filters: () => [string, string], scope: () => SearchScope | undefined) {
  const route = useRoute(), router = useRouter(), auth = useAuthStore()
  watch([rows, restored, () => route.fullPath, ready, () => auth.generation], async (_, __, onCleanup) => {
    if (!ready() || route.name !== 'library' || route.query.edge || route.query.locate) return
    const target = readLibraryTarget(restored.value || route.query.item || route.query.cursor)
    if (!target || rows.value.some(row => itemKey(row) === itemKey(target))) return
    let active = true
    onCleanup(() => { active = false })
    try {
      const range = scope()
      if (range) {
        const params = scopedParams(...filters(), range)
        const page = await findSearchPage(target.type, target.id, '', params, () => active)
        if (!active) return
        if (!page) {
          ElMessage.info('这篇记录已不在当前结果中，原筛选仍保留。')
          restored.value = undefined
          await router.replace({ name: 'library', query: {
            ...route.query, cursor: undefined, item: undefined, focusDate: undefined,
          } })
        } else if (route.query.at || route.query.until || page !== Number(route.query.page || 1)) {
          await router.replace({ name: 'library', query: {
            ...route.query, at: undefined, until: undefined, item: itemKey(target), cursor: undefined, page,
          } })
        }
        return
      }
      const entry = await fetchEntry(target.type, target.id)
      if (!active) return
      const args = filters()
      const { count, offset } = await readLibraryPosition(...args, entry.date)
      const last = Math.ceil((offset + count) / libraryPageSize)
      for (let page = Math.floor(offset / libraryPageSize) + 1; count && active && page <= last; page++) {
        if (!route.query.at && !route.query.until && !route.query.chapter && page === Number(route.query.page || 1)) continue
        const result = await readLibrary(...args, page)
        if (!active) return
        if (!result.records.some(row => itemKey(row) === itemKey(target))) continue
        await router.replace({ name: 'library', query: {
          ...route.query, at: undefined, until: undefined, chapter: undefined, cursor: undefined, item: itemKey(target), focusDate: entry.date,
          page,
        } })
        return
      }
      if (active) ElMessage.info('这篇记录已不在当前结果中，原筛选仍保留。')
    } catch (cause) {
      if (!active) return
      ElMessage.info(cause instanceof ApiError && cause.status === 404
        ? '这篇记录已经移除，原筛选仍保留。' : '暂时无法定位这篇记录，请稍后再试。')
    }
  }, { flush: 'post' })
}
