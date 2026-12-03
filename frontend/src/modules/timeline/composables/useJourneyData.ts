import { trialIllustrationUrl } from '@/shared/utils/media'
import { computed, onBeforeUnmount, ref, shallowReactive, watch, type Ref } from 'vue'
import { useTimeline } from './useTimeline'
import { calendar, clamp, MAX_DAY, MIN_DAY, period, timeAt, type CameraPosition, type JourneyLevel } from '../utils/journeyTime'
import type { JourneyMemory } from '../types/journey'
import type {
  TimelineYearOverview,
  TimelineYearDetail,
  TimelineMonthDetail,
  TimelinePeriodOverview,
} from '../types/timeline'
import { todayKey } from '@/shared/utils/date'

type BucketValue = TimelineYearOverview[] | TimelineYearDetail | TimelineMonthDetail
interface Bucket { status: 'loading' | 'ready' | 'error'; value?: BucketValue; error?: string }
interface BucketLoad { key: string; generation: number; load: () => Promise<BucketValue> }
const MAX_BUCKETS = 48, CONCURRENCY = 3
/** Scope-local bounded cache. Pending/empty/failed are deliberately different states. */
export function useJourneyData(scope: Ref<string>) {
  const timeline = useTimeline()
  const buckets = shallowReactive(new Map<string, Bucket>())
  const pending = ref(0)
  let generation = 0
  let active = 0
  let disposed = false
  let queue: BucketLoad[] = []
  let visibleBucketKeys = new Set<string>()
  let lastView: { camera: CameraPosition; width: number } | undefined
  function evictUnusedBuckets() {
    for (const key of buckets.keys()) {
      if (buckets.size <= MAX_BUCKETS) break
      if (!visibleBucketKeys.has(key) && buckets.get(key)?.status !== 'loading') buckets.delete(key)
    }
  }
  function startQueuedLoads() {
    if (disposed) return
    while (active < CONCURRENCY && queue.length) {
      const job = queue.shift()!
      if (job.generation !== generation || !visibleBucketKeys.has(job.key)) {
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
    visibleBucketKeys.add(key)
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
    visibleBucketKeys = new Set()
    // Read the visible range plus a small buffer, never all years or every date's full record.
    const left = calendar(clamp(timeAt(-100, camera, width), MIN_DAY, MAX_DAY))
    const right = calendar(clamp(timeAt(width + 100, camera, width), MIN_DAY, MAX_DAY))
    for (let y = left.year; y <= right.year; y++) {
      const span = camera.scale < .16 ? 20 : 4
      const start = Math.max(1000, Math.floor(y / span) * span), end = Math.min(9999, start + span - 1)
      queueBucketLoad(`years:${start}:${span}`, () => timeline.years(start, end))
      if (camera.scale >= 1.55) queueBucketLoad(`months:${y}`, () => timeline.year(y))
      if (camera.scale >= 12) for (let m = 1; m <= 12; m++) {
        if ((y === left.year && m < left.month) || (y === right.year && m > right.month)) continue
        queueBucketLoad(`days:${y}-${String(m).padStart(2, '0')}`, () => timeline.month(y, m))
      }
    }
    // A queued but obsolete bucket must not stay permanently in "loading" when revisited.
    queue = queue.filter(job => {
      if (job.generation === generation && visibleBucketKeys.has(job.key)) return true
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
    let row: TimelinePeriodOverview | undefined, profile: TimelineYearOverview | undefined
    let monthTitle: string | undefined
    let monthCoverMediaId: string | null | undefined
    let monthHasSummary = false
    if (status === 'ready') {
      if (level === 'year') { profile = (bucket!.value as TimelineYearOverview[]).find(r => r.year === year); row = profile }
      else if (level === 'month') {
        const overview = (bucket!.value as TimelineYearDetail).months.find(r => r.month === month)
        row = overview
        monthTitle = overview?.title ?? undefined
        monthCoverMediaId = overview?.coverMediaId
        monthHasSummary = !!overview?.hasSummary
      } else row = (bucket!.value as TimelineMonthDetail).days.find(r => r.date === p.key)
    }
    const preview = row?.preview
    const hasMonthProfile = !!(monthTitle || monthCoverMediaId || monthHasSummary)
    const hasYearProfile = !!(profile?.title || profile?.summary || profile?.coverMediaId)
    const entryTitle = preview?.title || (level === 'day' ? preview?.snippet : undefined)
    const periodTitle = level === 'month'
      ? monthTitle || (hasMonthProfile ? '本月回顾' : preview ? '本月概况' : '这个月还没有记录')
      : profile?.title || entryTitle || (hasYearProfile ? '年度回顾' : preview ? '这一段的记录'
        : level === 'day' ? '这一天还没有记录' : '这一年还没有记录')
    const yearCover = profile?.coverMediaId ? timeline.cover(profile.coverMediaId) : trialIllustrationUrl(profile?.illustrationId, 'small')
    const entryCover = preview?.coverMediaId ? timeline.cover(preview.coverMediaId) : trialIllustrationUrl(preview?.illustrationId, 'small')
    const monthCover = monthCoverMediaId ? timeline.cover(monthCoverMediaId) : null
    const cover = yearCover ?? monthCover ?? entryCover
    return {
      entry: hasYearProfile ? undefined : preview ?? undefined,
      key: p.key, day: p.start, level, status,
      label: level === 'year' ? `${year} 年` : level === 'month' ? `${year} 年 ${month} 月` : `${year} 年 ${month} 月 ${calendar(p.start).day} 日`,
      title: status === 'loading' ? '正在找回这段回忆…' : status === 'error' ? '这段回忆暂时未能打开' : periodTitle,
      summary: status === 'error' ? bucket?.error || '请稍后重试' : profile?.summary || preview?.snippet || (status === 'ready' ? '这里还没有留下记录。' : '时间刻度已展开，记录正在加载。'),
      cover,
      kinds: row ? [
        { type: 'diary' as const, count: row.diaryCount },
        { type: 'study' as const, count: row.studyCount },
        { type: 'event' as const, count: row.eventCount },
      ].filter(kind => kind.count > 0) : [],
      eventCount: row?.eventCount || 0,
      count: row ? row.diaryCount + row.studyCount + row.eventCount : 0,
      source: hasYearProfile || hasMonthProfile ? 'profile' : preview ? 'entry' : 'empty',
      future: p.key > todayKey().slice(0, p.key.length),
    }
  }
  function retryFailedPeriods() {
    for (const [key, bucket] of buckets) if (bucket.status === 'error') buckets.delete(key)
    if (lastView) loadVisiblePeriods(lastView.camera, lastView.width)
  }
  watch(scope, () => { generation++; queue = []; buckets.clear(); if (lastView) loadVisiblePeriods(lastView.camera, lastView.width) }, { flush: 'sync' })
  onBeforeUnmount(() => { disposed = true; generation++; queue = []; buckets.clear() })
  return { loadVisiblePeriods, getPeriodPreview, retryFailedPeriods, pending, errors: computed(() => [...visibleBucketKeys].filter(k => buckets.get(k)?.status === 'error').length) }
}
