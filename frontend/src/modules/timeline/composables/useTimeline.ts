import { computed } from 'vue'
import { useRoute, useRouter, type LocationQueryRaw } from 'vue-router'
import { fetchDayDetail, fetchEntry, fetchMonthDetail, fetchTimelineBounds, fetchTimelineYears, fetchYearDetail } from '../api/timeline.api'
import { ENTRY_TYPES, type TimelineEntrySummary } from '../types/timeline'
import { useTimelineStore } from '../stores/timeline'
import { useAuthStore } from '@/stores/auth'
import { useResource } from '@/shared/composables/useResource'
import { mediaUrl } from '@/shared/utils/media'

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

  const recordTypeQuery = (): LocationQueryRaw => types.value ? { types: types.value } : {}
  const href = (suffix = '', extra: LocationQueryRaw = {}) => ({ path: '/timeline' + suffix, query: { ...recordTypeQuery(), ...extra } })
  const yearLink = (year: number) => href(`/year/${year}`)
  const monthLink = (year: number, month: number) => href(`/year/${year}/month/${month}`)
  // Carry the departure camera through days, reading, pagination and reloads.
  function readCameraQuery(): LocationQueryRaw {
    const { center, scale, offset } = route.query
    if (typeof center !== 'string' || typeof scale !== 'string' || !Number.isFinite(Number(scale)) || Number(scale) <= 0) return {}
    return { center, scale, offset: typeof offset === 'string' ? offset : undefined }
  }
  const returnLink = (date: string) => href('', { center: date, scale: '65', ...readCameraQuery() })
  const dayLink = (date: string) => href(`/day/${date}`, readCameraQuery())
  const entryLink = (entry: TimelineEntrySummary) =>
    href(`/day/${entry.date}/${entry.type}/${encodeURIComponent(entry.id)}`, readCameraQuery())

  function readPageNumber(key: string) {
    const page = Number(route.query[key])
    return Number.isSafeInteger(page) && page > 0 ? page : 1
  }

  function filter(value?: string) {
    void router.replace({ path: route.path, query: { ...readCameraQuery(), types: value } })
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
    types, href, returnLink, yearLink, monthLink, dayLink, entryLink, filter, paginate, load,
    bounds: () => fetchTimelineBounds(types.value),
    cover: mediaUrl,
    years: (from?: number, to?: number) => fetchTimelineYears(types.value, from, to),
    year: (year: number, page = readPageNumber('eventPage')) => fetchYearDetail(year, types.value, page),
    month: (year: number, month: number) => fetchMonthDetail(year, month, types.value),
    day: (date: string) => {
      const params = { types: types.value, diaryPage: readPageNumber('diaryPage'), studyPage: readPageNumber('studyPage'), eventPage: readPageNumber('eventPage') }
      return fetchDayDetail(date, params)
    },
    entry: fetchEntry,
  }
}
