import { computed, readonly, ref } from 'vue'
import { reducedMotion as journeyReduced } from '@/shared/composables/useMotionPreference'

export { journeyReduced }

export const timelineScenes = [
  { value: 'steps', printable: true, label: '花下石阶', description: '随月份换季，滑动时风过枝头' },
  { value: 'plain', printable: false, label: '纸间', description: '温暖纸色与安静星光' },
  { value: 'lake', printable: true, label: '湖畔', description: '远山、湖面与柔软水纹' },
  { value: 'stars', printable: false, label: '星野', description: '群山之上，偶有流星划过' },
  { value: 'city', printable: false, label: '灯火', description: '江畔暮色、车流与万家灯火' },
  { value: 'ribbon', printable: false, label: '流光', description: '随岁月缓缓流动的极光' },
  { value: 'rain', printable: false, label: '窗雨', description: '微风里，细雨斜落窗前' },
  { value: 'snow', printable: false, label: '初雪', description: '远近不同的轻盈雪片' },
  { value: 'fireflies', printable: false, label: '浮萤', description: '散落在日常里的微光' },
] as const

export type TimelineScene = typeof timelineScenes[number]['value']
const storageKey = 'mylife.timeline.scene'
const scene = ref<TimelineScene>('plain')
try {
  const saved = localStorage.getItem(storageKey)
  scene.value = timelineScenes.find(option => option.value === saved)?.value ?? 'plain'
} catch { /* Storage may be unavailable in private browsing. */ }

export const timelineScene = readonly(scene)
// 窗雨和初雪借用湖畔底图，雨雪在独立图层上，仅印底图会丢失场景特征。
export const printableScene = computed(() => timelineScenes.some(item => item.value === scene.value && item.printable))

// 封面入口和进出长卷用同一个判断，正文之间的翻页独立于风景。
export function useJourneyMotion(reading: { animate: boolean; modes: { journey: boolean } }) {
  return computed(() => reading.modes.journey && reading.animate && !journeyReduced.value && printableScene.value)
}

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

// 全局减少动效临时优先，保留用户单独选择的背景偏好。
const motionKey = 'mylife.timeline.sceneMotion'
const sceneMotion = booleanPreference(motionKey)
export const sceneMotionActive = computed(() => sceneMotion.enabled.value && !journeyReduced.value)
export const setSceneMotion = sceneMotion.set

let hintShown = false
export function takeSceneMotionHint() {
  if (hintShown || !sceneMotionActive.value) return false
  hintShown = true
  try {
    if (localStorage.getItem(motionKey) || localStorage.getItem('mylife.timeline.motionHintSeen')) return false
    localStorage.setItem('mylife.timeline.motionHintSeen', '1')
  } catch { /* 仅在本次访问提示一次。 */ }
  return true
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
