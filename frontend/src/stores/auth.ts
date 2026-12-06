import { clearSessionDraftsAndPositions } from '@/modules/diary/draft'
import { defineStore } from 'pinia'
import { authApi } from '@/modules/auth/api/auth.api'
import { ApiError, cancelRequestsForPreviousSession } from '@/shared/api/http'
import { usePreviewStore } from './preview'
import type { User } from '@/shared/types/entities'

let restoring: Promise<void> | undefined

export const useAuthStore = defineStore('auth', {
  state: () => ({ user: null as User | null, initialized: false, restoreFailed: false, generation: 0 }),
  getters: {
    isLoggedIn: (state) => state.user !== null,
    displayName: (state) => state.user?.nickname || (state.user?.trial ? '体验访客' : state.user?.username ?? ''),
  },
  actions: {
    async init() {
      if (this.initialized) return
      const generation = this.generation
      restoring ??= authApi.me()
        .then((user) => {
          if (this.generation !== generation) return
          this.user = user
          this.initialized = true
          this.restoreFailed = false
        })
        .catch((error: unknown) => {
          if (this.generation !== generation) return
          if (error instanceof ApiError && error.status === 401) {
            this.user = null
            this.initialized = true
            this.restoreFailed = false
          } else {
            this.restoreFailed = true
          }
        })
        .finally(() => { restoring = undefined })
      await restoring
    },
    setSession(user: User | null) {
      clearSessionDraftsAndPositions()
      cancelRequestsForPreviousSession()
      usePreviewStore().$reset()
      this.generation++
      this.user = user
      this.initialized = true
      this.restoreFailed = false
    },
    async login(username: string, password: string) {
      const user = await authApi.login({ username, password })
      this.setSession(user)
    },
    async startTrial(templateKey?: string) {
      const user = await authApi.startTrial(templateKey)
      this.setSession(user)
    },
    async register(username: string, password: string, nickname?: string, inviteCode?: string) {
      await authApi.register({ username, password, nickname, inviteCode })
    },
    async logout() {
      await authApi.logout()
      this.setSession(null)
    },
  },
})
