import { computed } from 'vue'
import { useRoute, useRouter, type LocationQueryRaw } from 'vue-router'
import { fetchDayDetail, fetchEntry, fetchMonthDetail, fetchTimelineBounds, fetchTimelineYears, fetchYearDetail } from '../api/timeline.api'
import { ENTRY_TYPES, type EntryType, type TimelineEntrySummary } from '../types/timeline'
import { demoTimeline } from '../demo/demoTimeline'
import { useTimelineStore } from '../stores/timeline'
import { useAuthStore } from '@/stores/auth'
import { useResource } from '@/shared/composables/useResource'
import { mediaUrl } from '@/shared/utils/media'

export function useTimeline() {
  const route = useRoute()
  const router = useRouter()
  const auth = useAuthStore()
  const store = useTimelineStore()
  const demo = computed(() => route.meta.demo === true)
  const base = computed(() => demo.value ? '/demo' : '/timeline')
  const types = computed(() => {
    const raw = route.query.types
    if (typeof raw !== 'string') return undefined
    const selected = ENTRY_TYPES.filter(type => raw.split(',').includes(type))
    return selected.length && selected.length < 3 ? selected.join(',') : undefined
  })

  const query = (): LocationQueryRaw => types.value ? { types: types.value } : {}
  const href = (suffix = '', extra: LocationQueryRaw = {}) => ({ path: base.value + suffix, query: { ...query(), ...extra } })
  const yearLink = (year: number) => href(`/year/${year}`)
  const monthLink = (year: number, month: number) => href(`/year/${year}/month/${month}`)
  const dayLink = (date: string) => href(`/day/${date}`)
  const entryLink = (entry: TimelineEntrySummary) =>
    href(`/day/${entry.date}/${entry.type}/${encodeURIComponent(entry.id)}`)

  function pageParam(key: string) {
    const page = Number(route.query[key])
    return Number.isSafeInteger(page) && page > 0 ? page : 1
  }

  function filter(value?: string) {
    void router.replace({ path: route.path, query: value ? { types: value } : {} })
  }

  function paginate(key: string, page: number) {
    void router.replace({ path: route.path, query: { ...route.query, [key]: page === 1 ? undefined : page } })
  }

  const load = <T>(read: () => Promise<T>) => useResource(async () => {
    if (!demo.value) {
      void auth.generation
      void store.revision
    }
    return read()
  })

  return {
    demo, types, href, yearLink, monthLink, dayLink, entryLink, filter, paginate, load,
    bounds: () => demo.value ? Promise.resolve(demoTimeline.bounds(types.value)) : fetchTimelineBounds(types.value),
    cover: (id: string) => demo.value ? demoTimeline.image(id) : mediaUrl(id),
    years: (from?: number, to?: number) => demo.value ? Promise.resolve(demoTimeline.years(types.value, from, to)) : fetchTimelineYears(types.value, from, to),
    year: (year: number, page = pageParam('eventPage')) => {
      return demo.value ? Promise.resolve(demoTimeline.year(year, types.value, page))
        : fetchYearDetail(year, types.value, page)
    },
    month: (year: number, month: number) => demo.value
      ? Promise.resolve(demoTimeline.month(year, month, types.value)) : fetchMonthDetail(year, month, types.value),
    day: (date: string) => {
      const params = { types: types.value, diaryPage: pageParam('diaryPage'), studyPage: pageParam('studyPage'), eventPage: pageParam('eventPage') }
      return demo.value ? Promise.resolve(demoTimeline.day(date, params)) : fetchDayDetail(date, params)
    },
    entry: (type: EntryType, id: string) => demo.value
      ? Promise.resolve(demoTimeline.entry(type, id)) : fetchEntry(type, id),
  }
}
