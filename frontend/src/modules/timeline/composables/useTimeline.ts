import { computed } from 'vue'
import { useRoute, useRouter, type LocationQueryRaw } from 'vue-router'
import { fetchDayDetail, fetchEntry, fetchMonthDetail, fetchTimelineBounds, fetchTimelineYears, fetchYearDetail } from '../api/timeline.api'
import { ENTRY_TYPES, type TimelineEntrySummary } from '../types/timeline'
import { useTimelineStore } from '../stores/timeline'
import { useAuthStore } from '@/stores/auth'
import { useResource } from '@/shared/composables/useResource'
import { mediaThumbnailUrl } from '@/shared/utils/media'

export function useTimeline() {
  const route = useRoute()
  const router = useRouter()
  const auth = useAuthStore()
  const store = useTimelineStore()
  const types = computed(() => {
    const raw = route.query.types
    if (typeof raw !== 'string') return undefined
    const selected = ENTRY_TYPES.filter(type => raw.split(',').includes(type))
    return selected.length && selected.length < 3 ? selected.join(',') : undefined
  })

  const stageId = computed(() => {
    const raw = route.query.stageId
    return typeof raw === 'string' && /^[1-9]\d{0,18}$/.test(raw) ? raw : undefined
  })
  const filterQuery = () => ({ types: types.value, stageId: stageId.value })
  const href = (suffix = '', extra: LocationQueryRaw = {}) => ({ path: '/timeline' + suffix, query: { ...filterQuery(), ...extra } })
  const yearLink = (year: number) => href(`/year/${year}`)
  const monthLink = (year: number, month: number) => href(`/year/${year}/month/${month}`)
  const departure = computed(() => {
    const value = route.query.fromYearbook
    if (typeof value !== 'string' || !/^\/timeline(?:\/year\/\d{4}(?:\/month\/\d{1,2})?)?\?/.test(value)) return
    const target = router.resolve(value)
    if (['timeline', 'timeline-year', 'timeline-month'].includes(String(target.name))) return target.fullPath
  })
  // Carry the departure camera through days, reading, pagination and reloads.
  function readCameraQuery(): LocationQueryRaw {
    if (departure.value) return { fromYearbook: departure.value }
    const { center, scale, offset } = route.query
    if (typeof center !== 'string' || typeof scale !== 'string' || !Number.isFinite(Number(scale)) || Number(scale) <= 0) return {}
    return { center, scale, offset: typeof offset === 'string' ? offset : undefined }
  }
  const returnLink = (date: string) => departure.value || href('', { center: date, scale: '65', ...readCameraQuery() })
  const dayLink = (date: string) => href(`/day/${date}`, readCameraQuery())
  const entryLink = (entry: TimelineEntrySummary) =>
    href(`/day/${entry.date}/${entry.type}/${encodeURIComponent(entry.id)}`, readCameraQuery())

  function readPageNumber(key: string) {
    const page = Number(route.query[key])
    return Number.isSafeInteger(page) && page > 0 ? page : 1
  }

  function filter(value?: string) {
    void router.replace({ path: route.path, query: { ...readCameraQuery(), ...filterQuery(), types: value } })
  }

  function filterStage(value: string) {
    void router.replace({ path: route.path, query: { ...readCameraQuery(), ...filterQuery(), stageId: value || undefined } })
  }

  function paginate(key: string, page: number) {
    void router.replace({ path: route.path, query: { ...route.query, [key]: page === 1 ? undefined : page } })
  }

  const load = <T>(read: () => Promise<T>) => useResource(async () => {
    void auth.generation
    void store.revision
    return read()
  })

  return {
    types, stageId, filterQuery, href, departure, returnLink, yearLink, monthLink, dayLink, entryLink, filter, filterStage, paginate, load,
    bounds: () => fetchTimelineBounds(types.value, stageId.value),
    cover: mediaThumbnailUrl,
    years: (from?: number, to?: number) => fetchTimelineYears(types.value, from, to, stageId.value),
    year: (year: number, page = readPageNumber('eventPage')) => fetchYearDetail(year, types.value, page, stageId.value),
    month: (year: number, month: number) => fetchMonthDetail(year, month, types.value, stageId.value),
    day: (date: string) => {
      const params = { ...filterQuery(), diaryPage: readPageNumber('diaryPage'), studyPage: readPageNumber('studyPage'), eventPage: readPageNumber('eventPage') }
      return fetchDayDetail(date, params)
    },
    entry: fetchEntry,
  }
}
