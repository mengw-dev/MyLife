import { clearSessionDraftsAndPositions } from '@/modules/diary/draft'
import { defineStore } from 'pinia'
import { authApi } from '@/modules/auth/api/auth.api'
import { announceSessionChange } from '@/modules/auth/sessionChange'
import { ApiError, cancelRequestsForPreviousSession, setRequestUser } from '@/shared/api/http'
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
      if (restoring) return restoring
      const pending = authApi.me()
        .then((user) => {
          if (this.generation !== generation) return
          this.user = user
          setRequestUser(user.id)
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
        .finally(() => { if (restoring === pending) restoring = undefined })
      restoring = pending
      await pending
    },
    setSession(user: User | null, reason: 'explicit' | 'expired' | 'changed' = 'explicit') {
      // 被动过期不能删除未同步的唯一副本；重新登录仅保留同一正式账号的草稿。
      const owner = reason === 'expired' ? this.user : user
      clearSessionDraftsAndPositions(owner && !owner.trial ? owner.id : undefined)
      restoring = undefined
      cancelRequestsForPreviousSession()
      setRequestUser(user?.id)
      usePreviewStore().$reset()
      this.generation++
      this.user = user
      this.initialized = reason !== 'changed'
      this.restoreFailed = false
      if (reason === 'explicit') announceSessionChange()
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
