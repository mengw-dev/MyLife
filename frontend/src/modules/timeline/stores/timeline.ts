import { defineStore } from 'pinia'
import { todayKey } from '@/shared/utils/date'
import { useAuthStore } from '@/stores/auth'
import { fetchTimelineBounds } from '../api/timeline.api'
import type { TimelineBounds } from '../types/timeline'
import { includeVisit, journeyRange, levelBounds, period, type JourneyLevel, type JourneyRange } from '../utils/journeyTime'

interface Visit { day: number; level: JourneyLevel; generation: number }

// Timeline pages read on entry. The revision refreshes mounted consumers after a write.
export const useTimelineStore = defineStore('timeline', {
  state: () => ({
    revision: 0,
    bounds: null as TimelineBounds | null,
    boundsGeneration: -1,
    boundsOwner: -1,
    boundsFailed: false,
    boundsRequest: 0,
    visit: null as Visit | null,
  }),
  getters: {
    recordedRange(state) {
      const bounds = state.boundsOwner === useAuthStore().generation ? state.bounds : null
      return journeyRange(todayKey(), bounds?.firstDate, bounds?.lastDate, bounds?.firstRecordDate, bounds?.lastRecordDate)
    },
    range(): JourneyRange {
      const visit = this.visit
      return visit?.generation === useAuthStore().generation
        ? includeVisit(this.recordedRange, visit.day, visit.level) : this.recordedRange
    },
  },
  actions: {
    allowVisit(day: number, level: JourneyLevel = 'day') {
      const { start, end } = levelBounds(this.recordedRange, level)
      const tick = period(day, level).start
      if (tick >= start && tick <= end) return
      this.visit = { day: tick, level, generation: useAuthStore().generation }
    },
    async refreshBounds() {
      const auth = useAuthStore()
      const generation = auth.generation
      const revision = this.revision
      const request = ++this.boundsRequest
      // 范围以整个年鉴为准，切换内容类型或人生阶段不改变可浏览年份。
      const bounds = await fetchTimelineBounds().catch(() => null)
      if (auth.generation !== generation || this.revision !== revision || request !== this.boundsRequest) return
      this.boundsFailed = !bounds
      if (bounds || this.boundsOwner !== generation) this.bounds = bounds
      this.boundsOwner = generation
      this.boundsGeneration = generation
    },
    invalidateTimelineData() {
      this.revision++
      this.boundsGeneration = -1
    },
  },
})
