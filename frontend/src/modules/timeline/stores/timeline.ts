import { defineStore } from 'pinia'

// Timeline pages read on entry. The revision refreshes mounted consumers after a write.
export const useTimelineStore = defineStore('timeline', {
  state: () => ({ revision: 0 }),
  actions: {
    invalidateTimelineData() {
      this.revision++
    },
  },
})
