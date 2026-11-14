import type { Router } from 'vue-router'
import { useAuthStore } from '@/stores/auth'

export const registrationOpen = import.meta.env.DEV &&
  (import.meta.env.VITE_ALLOW_REGISTRATION === 'true' || import.meta.env.VITE_USE_MOCK === 'true')

export function setupGuards(router: Router) {
  router.beforeEach(async (to) => {
    if (to.meta.demo) return true
    const auth = useAuthStore()
    await auth.init()
    const isAuthPage = to.name === 'login' || to.name === 'register'
    if (auth.isLoggedIn) return isAuthPage ? { path: '/timeline' } : true
    if (to.name === 'register' && !registrationOpen) return { path: '/login' }
    if (isAuthPage) return true
    if (to.redirectedFrom?.path === '/') return { path: '/demo' }
    return { path: '/login', query: { redirect: to.fullPath } }
  })

  router.afterEach((to) => {
    document.title = `${String(to.meta.title ?? '我的年鉴')} · MyLife`
  })
}
