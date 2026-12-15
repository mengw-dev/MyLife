import { nextTick, onScopeDispose, watch, type Ref } from 'vue'
import { useRoute, useRouter, type LocationQueryRaw } from 'vue-router'
import { useAuthStore } from '@/stores/auth'
import { readPageNumber } from '@/shared/utils/pagination'

export { listOrigin } from '@/shared/utils/listOrigin'

export function useListVisit(loading: Ref<boolean>) {
  const route = useRoute()
  const router = useRouter()
  const path = route.path
  const key = 'mylife.listVisit.' + useAuthStore().user?.id + path
  const initialPage = readPageNumber(route.query.page)
  const initialSize = readPageNumber(route.query.pageSize, 10, 100)
  const listElement = () => document.querySelector<HTMLElement>('[data-reading-list]')

  function sync(page: number, size: number, filters: LocationQueryRaw = {}) {
    if (route.path !== path) return
    const query = { ...route.query, ...filters, page: page > 1 ? page : undefined, pageSize: size !== 10 ? size : undefined }
    if (router.resolve({ path, query }).fullPath !== route.fullPath) void router.replace({ path, query })
  }

  function remember(id: string) {
    const list = listElement()
    const parent = list?.parentElement?.closest('.scroll-content')
    try {
      sessionStorage.setItem(key, JSON.stringify({
        path: route.fullPath, id, y: window.scrollY, top: list?.scrollTop, outer: parent?.scrollTop,
      }))
    } catch { /* URL filters still work when session storage is disabled. */ }
  }

  let frame = 0
  const stop = watch(loading, async busy => {
    if (busy) return
    stop()
    await nextTick()
    frame = requestAnimationFrame(() => {
      if (route.path !== path) return
      try {
        const item = JSON.parse(sessionStorage.getItem(key) || 'null')
        sessionStorage.removeItem(key)
        if (!item || item.path !== route.fullPath) return
        const list = listElement()
        list?.parentElement?.closest('.scroll-content')?.scrollTo(0, item.outer || 0)
        list?.scrollTo(0, item.top || 0)
        window.scrollTo(0, item.y)
        const hit = Array.from(list?.querySelectorAll<HTMLElement>('[data-reading-id]') || [])
          .find(node => node.dataset.readingId === item.id)
        hit?.focus({ preventScroll: true })
      } catch { /* A private window may not offer session storage. */ }
    })
  }, { flush: 'post' })
  onScopeDispose(() => cancelAnimationFrame(frame))
  return { initialPage, initialSize, sync, remember, route }
}
