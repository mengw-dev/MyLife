import { buildJourneyMemory } from '../utils/journeyMemory'
import { computed, onScopeDispose, ref, shallowReactive, shallowRef, watch, type Ref } from 'vue'
import type { useTimeline } from './useTimeline'
import { calendar, detailLevel, levelBounds, period, timeAt, type CameraPosition, type JourneyLevel, type JourneyRange } from '../utils/journeyTime'
import type { JourneyMemory } from '../types/journey'
import type {
  TimelineYearOverview,
  TimelineYearDetail,
  TimelineMonthDetail,
  TimelinePeriodOverview,
} from '../types/timeline'

type BucketValue = TimelineYearOverview[] | TimelineYearDetail | TimelineMonthDetail
interface Bucket { status: 'loading' | 'ready' | 'error'; value?: BucketValue; error?: string }
interface BucketLoad { key: string; generation: number; load: () => Promise<BucketValue> }
const MAX_BUCKETS = 48, CONCURRENCY = 3
/** Scope-local bounded cache. Pending/empty/failed are deliberately different states. */
export function useJourneyData(
  scope: Ref<string>,
  range: Ref<JourneyRange>,
  timeline: Pick<ReturnType<typeof useTimeline>, 'years' | 'year' | 'month'>,
) {
  const buckets = shallowReactive(new Map<string, Bucket>())
  const pending = ref(0)
  let generation = 0
  let active = 0
  let disposed = false
  let queue: BucketLoad[] = []
  const visibleBucketKeys = shallowRef(new Set<string>())
  let lastView: { camera: CameraPosition; width: number } | undefined
  function evictUnusedBuckets() {
    for (const key of buckets.keys()) {
      if (buckets.size <= MAX_BUCKETS) break
      if (!visibleBucketKeys.value.has(key) && buckets.get(key)?.status !== 'loading') buckets.delete(key)
    }
  }
  function startQueuedLoads() {
    if (disposed) return
    while (active < CONCURRENCY && queue.length) {
      const job = queue.shift()!
      if (job.generation !== generation || !visibleBucketKeys.value.has(job.key)) {
        if (job.generation === generation) buckets.delete(job.key)
        continue
      }
      active++
      pending.value = active
      void job.load().then(value => {
        if (!disposed && job.generation === generation) buckets.set(job.key, { status: 'ready', value })
      }).catch(cause => {
        if (!disposed && job.generation === generation) buckets.set(job.key, { status: 'error', error: cause instanceof Error ? cause.message : '暂时无法读取回忆' })
      }).finally(() => {
        active--
        pending.value = active
        evictUnusedBuckets()
        startQueuedLoads()
      })
    }
  }
  function queueBucketLoad(key: string, load: BucketLoad['load']) {
    const old = buckets.get(key)
    if (old) {
      buckets.delete(key)
      buckets.set(key, old)
      return
    }
    buckets.set(key, { status: 'loading' })
    queue.push({ key, generation, load })
  }
  function loadVisiblePeriods(camera: CameraPosition, width: number) {
    if (disposed) return
    lastView = { camera: { ...camera }, width }
    const nextKeys = new Set<string>()
    function include(key: string, load: BucketLoad['load']) {
      if (nextKeys.has(key)) return
      nextKeys.add(key)
      queueBucketLoad(key, load)
    }
    // Read the visible range plus a small buffer, never all years or every date's full record.
    const { start: firstDay, end: lastDay } = levelBounds(range.value, detailLevel(camera.scale))
    const left = calendar(Math.max(timeAt(-100, camera, width), firstDay))
    const right = calendar(Math.min(timeAt(width + 100, camera, width), lastDay))
    for (let y = left.year; y <= right.year; y++) {
      const span = camera.scale < .16 ? 20 : 4
      const start = Math.floor(y / span) * span
      include(`years:${start}:${span}`, () =>
        timeline.years(Math.max(1000, start), Math.min(9999, start + span - 1)))
      if (camera.scale >= 1.55) include(`months:${y}`, () => timeline.year(y))
      if (camera.scale >= 12) for (let m = 1; m <= 12; m++) {
        if ((y === left.year && m < left.month) || (y === right.year && m > right.month)) continue
        include(`days:${y}-${String(m).padStart(2, '0')}`, () => timeline.month(y, m))
      }
    }
    // 即使新视口全部命中缓存，也要让错误提示改为订阅这一组日期。
    visibleBucketKeys.value = nextKeys
    // A queued but obsolete bucket must not stay permanently in "loading" when revisited.
    queue = queue.filter(job => {
      if (job.generation === generation && nextKeys.has(job.key)) return true
      if (job.generation === generation) buckets.delete(job.key)
      return false
    })
    evictUnusedBuckets(); startQueuedLoads()
  }
  function getPeriodPreview(day: number, level: JourneyLevel): JourneyMemory {
    const p = period(day, level), { year, month } = calendar(p.start)
    const from = Math.max(1000, Math.floor(year / 4) * 4)
    const coarse = buckets.get(`years:${Math.max(1000, Math.floor(year / 20) * 20)}:20`)
    const fine = buckets.get(`years:${from}:4`)
    const annual = fine?.status === 'ready' ? fine : coarse?.status === 'ready' ? coarse : fine || coarse
    const bucket = level === 'year' ? annual : buckets.get(level === 'month' ? `months:${year}` : `days:${p.key.slice(0, 7)}`)
    const status = bucket?.status ?? 'loading'
    let row: TimelinePeriodOverview | undefined
    if (status === 'ready') {
      if (level === 'year') row = (bucket!.value as TimelineYearOverview[]).find(r => r.year === year)
      else if (level === 'month') row = (bucket!.value as TimelineYearDetail).months.find(r => r.month === month)
      else row = (bucket!.value as TimelineMonthDetail).days.find(r => r.date === p.key)
    }
    return buildJourneyMemory(day, level, status, row, bucket?.error)
  }
  function retryFailedPeriods() {
    for (const [key, bucket] of buckets) if (bucket.status === 'error') buckets.delete(key)
    if (lastView) loadVisiblePeriods(lastView.camera, lastView.width)
  }
  watch(scope, () => { generation++; queue = []; buckets.clear(); if (lastView) loadVisiblePeriods(lastView.camera, lastView.width) }, { flush: 'sync' })
  onScopeDispose(() => { disposed = true; generation++; queue = []; buckets.clear() })
  const errors = computed(() => [...visibleBucketKeys.value].filter(key => buckets.get(key)?.status === 'error').length)
  return { loadVisiblePeriods, getPeriodPreview, retryFailedPeriods, pending, errors }
}
