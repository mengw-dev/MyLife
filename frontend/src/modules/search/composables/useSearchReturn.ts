import { computed } from 'vue'
import { useRoute, useRouter } from 'vue-router'

export function useSearchReturn() {
  const route = useRoute()
  const router = useRouter()
  return computed(() => {
    const from = route.query.fromSearch
    if (typeof from !== 'string' || (from !== '/search' && !from.startsWith('/search?'))) return undefined
    const target = router.resolve(from)
    return target.name === 'search' ? { name: 'search', query: target.query } : undefined
  })
}
