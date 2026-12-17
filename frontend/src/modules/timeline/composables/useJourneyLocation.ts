import { onBeforeUnmount, watch, type Ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { useAuthStore } from '@/stores/auth'
import { useTimelineStore } from '../stores/timeline'
import { useTimeline } from './useTimeline'
import { calendar, cameraForRoutePeriod, constrain, dateKey, dayNumber, detailLevel, type CameraPosition, type JourneyRange } from '../utils/journeyTime'
import { readJourneyCamera, readJourneyStartPreference, saveJourneyCamera } from './journeyStartPreference'
import { todayKey } from '@/shared/utils/date'

const JOURNEY_ROUTES = new Set(['timeline', 'timeline-year', 'timeline-month'])

/** Router and optional session storage speak dates/scales, never old screen pixels. */
export function useJourneyLocation(width: Ref<number>, range: Ref<JourneyRange>, apply: (camera: CameraPosition) => void) {
  const route = useRoute()
  const router = useRouter()
  const auth = useAuthStore()
  const timeline = useTimeline()
  const store = useTimelineStore()
  const internal = new Set<string>()
  // 导航守卫是异步的：跳转尚未完成时相机 settling 仍可能写回 URL 并顶掉本次跳转。
  let leftJourney = false
  const removeGuard = router.beforeEach(to => { leftJourney = !JOURNEY_ROUTES.has(String(to.name)) })
  function restoreCameraFromLocation(): CameraPosition {
    const center = typeof route.query.center === 'string' ? dayNumber(route.query.center) : NaN
    const offset = typeof route.query.offset === 'string' ? Number(route.query.offset) : 0
    const scale = typeof route.query.scale === 'string' ? Number(route.query.scale) : NaN
    // 在下方按实际资料范围统一裁剪；预先扣除半屏会把 1000/9999 年的边界日期挪走。
    if (Number.isFinite(center) && Number.isFinite(offset) && offset >= 0 && offset < 1 && Number.isFinite(scale) && scale > 0) return { center: center + offset, scale }
    const at = typeof route.query.at === 'string' ? route.query.at : ''
    const legacy = dayNumber(at.length === 4 ? `${at}-01-01` : at.length === 7 ? `${at}-01` : at)
    const periodCamera = cameraForRoutePeriod(route.params.year, route.params.month, legacy, width.value, store.recordedRange)
    if (periodCamera) return periodCamera
    if (Number.isFinite(legacy)) return { center: legacy, scale: .65 }
    const from = Number(route.query.from)
    if (Number.isInteger(from) && from >= 1000 && from <= 9999) return constrain({ center: dayNumber(`${from}-01-01`) + 365 * 2, scale: .65 }, width.value)
    const user = auth.user
    if (user && readJourneyStartPreference(user.id, user.trial).mode === 'continue') {
      const saved = readJourneyCamera(user.id, user.trial)
      if (saved) return saved
    }
    const recent = store.bounds?.recentDate || store.bounds?.lastDate
    return recent ? { center: dayNumber(recent), scale: .65 } : { center: dayNumber(todayKey()), scale: 65 }
  }
  // 在长卷内直接保存月度序言时不会触发路由守卫，也需要重读首尾。
  watch(() => store.revision, () => {
    if (!leftJourney) void store.refreshBounds()
  })
  watch(() => [route.fullPath, auth.generation], () => {
    if (internal.delete(route.fullPath)) return
    if (!JOURNEY_ROUTES.has(String(route.name))) return
    const requested = restoreCameraFromLocation()
    store.allowVisit(requested.center, detailLevel(requested.scale))
    const camera = constrain(requested, width.value, range.value)
    apply(camera)
    if (camera.center !== requested.center) void saveCameraLocation(camera)
    if (auth.user && (route.query.center || route.params.year)) {
      saveJourneyCamera(auth.user.id, auth.user.trial, camera)
    }
  }, { immediate: true })
  async function saveCameraLocation(camera: CameraPosition, push = false) {
    // 相机 settling 可能晚于用户离开时间线；此时写回 URL 会把用户拽回时间线。
    if (leftJourney || !JOURNEY_ROUTES.has(String(route.name))) return
    const c = constrain(camera, width.value, range.value)
    const part = calendar(c.center)
    const level = detailLevel(c.scale)
    const path = level === 'year' ? timeline.href().path : level === 'month' ? timeline.yearLink(part.year).path : timeline.monthLink(part.year, part.month).path
    const whole = Math.floor(c.center), fractional = Math.min(.999999, Math.max(0, c.center - whole))
    const target = { path, query: { ...timeline.filterQuery(), center: dateKey(whole), offset: fractional.toFixed(6), scale: c.scale.toFixed(5) } }
    const full = router.resolve(target).fullPath
    if (auth.user) saveJourneyCamera(auth.user.id, auth.user.trial, c)
    if (full === route.fullPath) return
    internal.add(full)
    try { await (push ? router.push(target) : router.replace(target)) } finally { internal.delete(full) }
  }
  onBeforeUnmount(() => { internal.clear(); removeGuard(); store.visit = null })
  return { saveCameraLocation }
}
