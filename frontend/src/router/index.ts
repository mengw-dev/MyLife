import { createRouter, createWebHistory } from 'vue-router'
import { routes } from './routes'
import { setupGuards } from './guards'
import { setUnauthorizedHandler } from '@/shared/api/http'
import { useAuthStore } from '@/stores/auth'

const router = createRouter({
  history: createWebHistory(),
  routes,
  scrollBehavior(_to, from, saved) {
    if (_to.path === from.path) return false
    const inJourney = (depth: unknown) => Number(depth) >= 1 && Number(depth) <= 3
    if (inJourney(_to.meta.depth) && inJourney(from.meta.depth) && _to.meta.demo === from.meta.demo) return false
    return saved || { top: 0 }
  },
})

setupGuards(router)
setUnauthorizedHandler(() => {
  const auth = useAuthStore()
  if (!auth.isLoggedIn) return
  auth.setSession(null)
  const current = router.currentRoute.value
  if (!current.meta.demo) {
    void router.replace({ path: '/login', query: { redirect: current.fullPath } })
  }
})

export default router
