import { createRouter, createWebHistory } from 'vue-router'
import { routes } from './routes'
import { setupGuards } from './guards'
import { setUnauthorizedHandler } from '@/shared/api/http'
import { observeSessionChanges } from '@/modules/auth/sessionChange'
import { ElMessageBox } from 'element-plus'
import { useAuthStore } from '@/stores/auth'

const router = createRouter({
  history: createWebHistory(),
  routes,
  scrollBehavior(_to, from, saved) {
    if (_to.path === from.path) return false
    const inJourney = (depth: unknown) => Number(depth) >= 1 && Number(depth) <= 3
    if (inJourney(_to.meta.depth) && inJourney(from.meta.depth)) return false
    return saved || { top: 0 }
  },
})

setupGuards(router)
function invalidateSession(reason: 'expired' | 'changed') {
  const auth = useAuthStore()
  if (reason === 'expired' && !auth.isLoggedIn) return
  const current = router.currentRoute.value
  auth.setSession(null, reason)
  ElMessageBox.close()
  if (current.meta.public) {
    if (reason === 'changed') void auth.init()
    return
  }
  // 仅同账号过期允许回原位置；跨标签切换后不沿用旧账号的编辑链接。
  void router.replace({
    path: '/login',
    force: true,
    query: reason === 'expired' ? { redirect: current.fullPath } : {},
  })
}

setUnauthorizedHandler(invalidateSession)
observeSessionChanges(() => invalidateSession('changed'))

export default router
