import { readonly, ref } from 'vue'

export { reducedMotion as journeyReduced } from '@/shared/composables/useMotionPreference'

type TimelineScene = 'plain' | 'lake'
const storageKey = 'mylife.timeline.scene'
const scene = ref<TimelineScene>('plain')
try {
  if (localStorage.getItem(storageKey) === 'lake') scene.value = 'lake'
} catch { /* Storage may be unavailable in private browsing. */ }

export const timelineScene = readonly(scene)
export function setTimelineScene(value: TimelineScene) {
  scene.value = value
  try { localStorage.setItem(storageKey, value) } catch { /* Keep the selection for this visit. */ }
}
