import { readonly, ref } from 'vue'

export { reducedMotion as journeyReduced } from '@/shared/composables/useMotionPreference'

export const timelineScenes = [
  { value: 'plain', label: '纸间', description: '温暖纸色与安静星光' },
  { value: 'lake', label: '湖畔', description: '远山、湖面与柔软水纹' },
  { value: 'ribbon', label: '流光', description: '随岁月缓缓流动的极光' },
  { value: 'rain', label: '窗雨', description: '细雨沿着窗玻璃滑落' },
  { value: 'snow', label: '初雪', description: '远近不同的轻盈雪片' },
  { value: 'fireflies', label: '浮萤', description: '散落在日常里的微光' },
] as const

export type TimelineScene = typeof timelineScenes[number]['value']
const storageKey = 'mylife.timeline.scene'
const scene = ref<TimelineScene>('plain')
try {
  const saved = localStorage.getItem(storageKey)
  scene.value = timelineScenes.find(option => option.value === saved)?.value ?? 'plain'
} catch { /* Storage may be unavailable in private browsing. */ }

export const timelineScene = readonly(scene)
export function setTimelineScene(value: TimelineScene) {
  scene.value = value
  try { localStorage.setItem(storageKey, value) } catch { /* Keep the selection for this visit. */ }
}

const weatherMotionKey = 'mylife.timeline.weatherMotion'
const weatherMotion = ref(true)
try {
  weatherMotion.value = localStorage.getItem(weatherMotionKey) !== 'off'
} catch { /* Keep the default when storage is unavailable. */ }

export const showWeatherMotion = readonly(weatherMotion)
export function setWeatherMotion(enabled: boolean) {
  weatherMotion.value = enabled
  try { localStorage.setItem(weatherMotionKey, enabled ? 'on' : 'off') } catch { /* Session only. */ }
}
