import { defineStore } from 'pinia'
import { todayKey } from '@/shared/utils/date'
import { useAuthStore } from '@/stores/auth'
import { fetchTimelineBounds } from '../api/timeline.api'
import type { TimelineBounds } from '../types/timeline'
import { journeyRange } from '../utils/journeyTime'

// Timeline pages read on entry. The revision refreshes mounted consumers after a write.
export const useTimelineStore = defineStore('timeline', {
  state: () => ({
    revision: 0,
    bounds: null as TimelineBounds | null,
    boundsGeneration: -1,
  }),
  getters: {
    range(state) {
      const bounds = state.boundsGeneration === useAuthStore().generation ? state.bounds : null
      return journeyRange(Number(todayKey().slice(0, 4)), bounds?.firstDate, bounds?.lastDate)
    },
  },
  actions: {
    async refreshBounds() {
      const auth = useAuthStore()
      const generation = auth.generation
      const revision = this.revision
      // 范围以整个年鉴为准，切换内容类型或人生阶段不改变可浏览年份。
      const bounds = await fetchTimelineBounds().catch(() => null)
      if (auth.generation !== generation || this.revision !== revision) return
      if (bounds || this.boundsGeneration !== generation) this.bounds = bounds
      this.boundsGeneration = generation
    },
    invalidateTimelineData() {
      this.revision++
      this.boundsGeneration = -1
    },
  },
})
