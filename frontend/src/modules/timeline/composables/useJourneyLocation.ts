import { onBeforeUnmount, watch, type Ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { useAuthStore } from '@/stores/auth'
import { useTimeline } from './useTimeline'
import { calendar, constrain, dateKey, dayNumber, detailLevel, insidePeriod, MAX_DAY, MIN_DAY, type CameraPosition } from '../utils/journeyTime'
import { todayKey } from '@/shared/utils/date'

/** Router and optional session storage speak dates/scales, never old screen pixels. */
export function useJourneyLocation(width: Ref<number>, apply: (camera: CameraPosition) => void) {
  const route = useRoute(), router = useRouter(), auth = useAuthStore(), timeline = useTimeline()
  const internal = new Set<string>()
  const cameraStorageKey = () => `mylife.camera.${timeline.demo.value ? 'demo' : auth.user?.id}`
  function restoreCameraFromLocation(): CameraPosition {
    const center = typeof route.query.center === 'string' ? dayNumber(route.query.center) : NaN
    const offset = typeof route.query.offset === 'string' ? Number(route.query.offset) : 0
    const scale = typeof route.query.scale === 'string' ? Number(route.query.scale) : NaN
    if (Number.isFinite(center) && Number.isFinite(offset) && offset >= 0 && offset < 1 && Number.isFinite(scale) && scale > 0) return constrain({ center: center + offset, scale }, width.value)
    const y = Number(route.params.year), m = Number(route.params.month)
    const at = typeof route.query.at === 'string' ? route.query.at : ''
    const legacy = dayNumber(at.length === 4 ? `${at}-01-01` : at.length === 7 ? `${at}-01` : at)
    if (y) {
      const start = dayNumber(`${y}-${String(m || 1).padStart(2, '0')}-01`)
      const frame = insidePeriod(start, m ? 'month' : 'year', width.value)
      return constrain({ ...frame, center: Number.isFinite(legacy) ? legacy : frame.center }, width.value)
    }
    if (Number.isFinite(legacy)) return constrain({ center: legacy, scale: .65 }, width.value)
    const from = Number(route.query.from)
    if (Number.isInteger(from) && from >= 1000 && from <= 9999) return constrain({ center: dayNumber(`${from}-01-01`) + 365 * 2, scale: .65 }, width.value)
    try {
      const raw = sessionStorage.getItem(cameraStorageKey())
      if (raw) {
        const saved = JSON.parse(raw) as CameraPosition
        if (Number.isFinite(saved.center) && saved.center >= MIN_DAY && saved.center <= MAX_DAY && Number.isFinite(saved.scale) && saved.scale > 0) return constrain(saved, width.value)
      }
    } catch { /* Recovery is optional; private records never live here. */ }
    if (timeline.demo.value) return constrain({center: dayNumber('2023-04-16'), scale:.65}, width.value)
    const year = Number(todayKey().slice(0, 4))
    return constrain({ center: dayNumber(`${year - 2}-07-01`), scale: .65 }, width.value)
  }
  watch(() => [route.fullPath, auth.generation], () => {
    if (internal.delete(route.fullPath)) return
    apply(restoreCameraFromLocation())
  }, { immediate: true })
  async function saveCameraLocation(camera: CameraPosition, push = false) {
    const c = constrain(camera, width.value), part = calendar(c.center), level = detailLevel(c.scale)
    const path = level === 'year' ? timeline.href().path : level === 'month' ? timeline.yearLink(part.year).path : timeline.monthLink(part.year, part.month).path
    const whole = Math.floor(c.center), fractional = Math.min(.999999, Math.max(0, c.center - whole))
    const target = { path, query: { ...(timeline.types.value ? { types: timeline.types.value } : {}), center: dateKey(whole), offset: fractional.toFixed(6), scale: c.scale.toFixed(5) } }
    const full = router.resolve(target).fullPath
    try { sessionStorage.setItem(cameraStorageKey(), JSON.stringify(c)) } catch { /* Optional browsing preference. */ }
    if (full === route.fullPath) return
    internal.add(full)
    try { await (push ? router.push(target) : router.replace(target)) } finally { internal.delete(full) }
  }
  onBeforeUnmount(() => internal.clear())
  return { saveCameraLocation }
}
