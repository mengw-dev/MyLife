import { diaryOrigin } from '@/modules/library/diaryLinks'
import type { Router } from 'vue-router'
import { readJourneyCamera, readJourneyStartPreference } from '@/modules/timeline/composables/journeyStartPreference'
import { useTimelineStore } from '@/modules/timeline/stores/timeline'
import { useAuthStore } from '@/stores/auth'
import { cloudDraftKeyPattern } from '@/shared/composables/useCloudDraft'
import { validDateKey } from '@/shared/utils/date'
import { ENTRY_TYPES } from '@/modules/timeline/types/timeline'

const journeyRoutes = new Set(['timeline', 'timeline-year', 'timeline-month'])

export function setupGuards(router: Router) {
  router.beforeEach(async (to, from) => {
    const date = to.params.date
    if (typeof date === 'string' && !validDateKey(date)) {
      return { path: '/timeline', query: to.query, replace: true }
    }
    const type = to.params.type
    const id = to.params.id
    if (typeof date === 'string' && type !== undefined &&
        (!ENTRY_TYPES.some(entryType => entryType === type) || typeof id !== 'string' || !/^[1-9]\d*$/.test(id))) {
      return { path: '/timeline/day/' + date, query: to.query, replace: true }
    }
    if (to.name === 'timeline-entry' && type === 'diary' && typeof date === 'string') {
      return { name: 'timeline-day', params: { date }, query: {
        ...diaryOrigin(to.query, date, router), focusType: type, focusId: String(id),
      } }
    }
    if (to.meta.public) return true
    const auth = useAuthStore()
    await auth.init()
    if (auth.restoreFailed) return true
    const isAuthPage = to.name === 'login' || to.name === 'register' || to.name === 'recover-password'
    if (auth.isLoggedIn && ['library-new', 'manage-note-new'].includes(String(to.name))
      && (typeof to.query.draft !== 'string' || !cloudDraftKeyPattern.test('new.' + to.query.draft))) {
      return { path: to.path, query: { ...to.query, draft: crypto.randomUUID() }, replace: to.name === 'manage-note-new' }
    }
    const timeline = useTimelineStore()
    if (auth.user && journeyRoutes.has(String(to.name))) {
      const entering = !journeyRoutes.has(String(from.name)) && !journeyRoutes.has(String(to.redirectedFrom?.name))
      if (entering || timeline.boundsGeneration !== auth.generation) await timeline.refreshBounds()
    }
    if (auth.user && to.name === 'timeline' && !Object.keys(to.query).length) {
      const preference = readJourneyStartPreference(auth.user.id, auth.user.trial)
      if (preference.mode === 'year') {
        return { path: '/timeline', query: { center: preference.year + '-07-01', scale: '.65' }, replace: true }
      }
      const continuing = preference.mode === 'continue' && readJourneyCamera(auth.user.id, auth.user.trial)
      if (!continuing) {
        const center = timeline.bounds?.recentDate || timeline.bounds?.lastDate
        if (center) {
          return { path: '/timeline', query: { center, scale: '.65' }, replace: true }
        }
      }
    }
    if (auth.isLoggedIn) return isAuthPage ? { path: '/timeline' } : true
    if (isAuthPage) return true
    return { path: '/login', query: { redirect: to.fullPath } }
  })

  router.afterEach((to) => {
    document.title = `${String(to.meta.title ?? '我的年鉴')} · MyLife`
  })
}
