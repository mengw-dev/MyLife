import { readonly, ref } from 'vue'

export { reducedMotion as journeyReduced } from '@/shared/composables/useMotionPreference'

export const timelineScenes = [
  { value: 'steps', label: '花下石阶', description: '随月份换季，滑动时风过枝头' },
  { value: 'plain', label: '纸间', description: '温暖纸色与安静星光' },
  { value: 'lake', label: '湖畔', description: '远山、湖面与柔软水纹' },
  { value: 'stars', label: '星野', description: '群山之上，偶有流星划过' },
  { value: 'city', label: '灯火', description: '江畔暮色、车流与万家灯火' },
  { value: 'ribbon', label: '流光', description: '随岁月缓缓流动的极光' },
  { value: 'rain', label: '窗雨', description: '微风里，细雨斜落窗前' },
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

function booleanPreference(key: string) {
  const enabled = ref(true)
  try {
    enabled.value = localStorage.getItem(key) !== 'off'
  } catch { /* 存储被禁用时沿用默认值。 */ }

  function set(value: boolean) {
    enabled.value = value
    try { localStorage.setItem(key, value ? 'on' : 'off') } catch { /* 仅当前页面生效。 */ }
  }
  return { enabled: readonly(enabled), set }
}

export const { enabled: showWeatherMotion, set: setWeatherMotion } =
  booleanPreference('mylife.timeline.weatherMotion')

// 写作时关闭预览雨雪，不应改变翻阅年鉴时的照片效果。
export const { enabled: showPreviewWeather, set: setPreviewWeather } =
  booleanPreference('mylife.timeline.previewWeather')

export const { enabled: seasonalLake, set: setSeasonalLake } =
  booleanPreference('mylife.timeline.seasonalLake')

export const precipitationLevels = [
  { value: 'soft', label: '轻柔' },
  { value: 'medium', label: '适中' },
  { value: 'strong', label: '明显' },
] as const

type PrecipitationLevel = typeof precipitationLevels[number]['value']
const intensityKey = 'mylife.timeline.precipitation'
const intensity = ref<PrecipitationLevel>('medium')
try {
  const saved = localStorage.getItem(intensityKey)
  intensity.value = precipitationLevels.find(option => option.value === saved)?.value ?? 'medium'
} catch { /* Storage may be unavailable in private browsing. */ }

export const precipitationIntensity = readonly(intensity)
export function setPrecipitationIntensity(level: PrecipitationLevel) {
  intensity.value = level
  try { localStorage.setItem(intensityKey, level) } catch { /* Session only. */ }
}
