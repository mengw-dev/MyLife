import { computed, nextTick, onScopeDispose, ref, shallowRef, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { useAuthStore } from '@/stores/auth'
import { ApiError } from '@/shared/api/http'
import { parseDateKey, toDateKey, validDateKey } from '@/shared/utils/date'
import { useListVisit } from '@/shared/composables/useListVisit'
import { usePageIndex } from '@/modules/yearbook/pageIndex'
import type { TimelineEntrySummary } from '../types/timeline'
import { useTimeline } from './useTimeline'
import { fetchDayDetail, fetchEntry } from '../api/timeline.api'
import { dayOrigin, daySummaries, focusKey, neighbors, pageJump, readDayFocus, swipeStep, type DayFocus } from '../utils/dayBook'

export function useDayBook() {
  const route = useRoute()
  const router = useRouter()
  const auth = useAuthStore()
  const timeline = useTimeline()
  // 路由按 path 挂载；离场动画期间保留原书页日期，不把下一天的内容读进旧组件。
  const date = String(route.params.date)
  const path = route.path
  const generation = auth.generation
  const origin = computed(() => dayOrigin(route.query.source, route.query.back))
  const focus = computed(() => readDayFocus(route.query.focusType, route.query.focusId))
  const temporary = computed(() => route.query.temporary === '1')
  const resume = computed(() => {
    const value = route.query.resumeDate
    return typeof value === 'string' && validDateKey(value) ? value : date
  })
  const index = usePageIndex(timeline.filterQuery)
  const page = computed(() => index.pageOf(date))
  const adjacent = computed(() => neighbors(index.matchingDates.value, date))
  const jump = ref('')
  const requested = computed(() => pageJump(jump.value, index.dates.value))
  const outside = computed(() => !!requested.value && !index.matchingDates.value.includes(requested.value))
  const surface = ref<HTMLElement>()
  let version = 0
  let frame = 0
  onScopeDispose(() => {
    version++
    cancelAnimationFrame(frame)
  })

  function select(target: string, wholeBook = false, anchor?: DayFocus) {
    if (!validDateKey(target) || route.path !== path || auth.generation !== generation) return
    const query = { ...route.query,
      focusType: anchor?.type, focusId: anchor?.id,
      temporary: wholeBook ? '1' : undefined, resumeDate: wholeBook ? resume.value : undefined,
      diaryPage: undefined, studyPage: undefined, eventPage: undefined,
    }
    return router.replace({ path: '/timeline/day/' + target, query })
  }

  const prefix = shallowRef<TimelineEntrySummary[]>()
  const resource = timeline.load(async () => {
    prefix.value = undefined
    const revision = ++version
    const active = () => auth.generation === generation && revision === version && route.path === path
    const target = focus.value
    const all = temporary.value
    const filters = all ? {} : timeline.filterQuery()
    if (!active()) return
    const entries = await daySummaries(date, filters, fetchDayDetail, active, rows => {
      if (!target && active()) prefix.value = rows
    })
    let note = ''
    if (active() && target && !entries.some(row => focusKey(row) === focusKey(target))) {
      // 只有目录中的原目标失配时才额外按标识核对，避免用旧页码或猜测其他记录。
      try {
        const actual = await fetchEntry(target.type, target.id)
        if (!active()) return
        if (actual.date !== date) {
          await select(actual.date, all, target)
          return
        }
        note = '这篇记录不在当前范围内。'
      } catch (cause) {
        if (!(cause instanceof ApiError && (cause.status === 404 || cause.code === 40401))) throw cause
        note = '这篇记录已移除，仍可阅读当天的其他内容。'
      }
    }
    return { entries, note }
  })
  const previewing = computed(() => resource.loading.value && !!prefix.value)
  const loading = computed(() => resource.loading.value && !previewing.value)
  const data = computed(() => previewing.value ? { entries: prefix.value!, note: '' } : resource.data.value)
  const visit = useListVisit(resource.loading)
  const focused = computed(() => focus.value && focusKey(focus.value))
  watch(resource.data, async result => {
    if (!result) return
    await nextTick()
    cancelAnimationFrame(frame)
    frame = requestAnimationFrame(() => {
      const list = surface.value
      if (!list || route.path !== path) return
      const leaf = Array.from(list.querySelectorAll<HTMLElement>('[data-reading-id]'))
        .find(item => item.dataset.readingId === focused.value)
      if (leaf && !list.contains(document.activeElement)) {
        leaf.focus({ preventScroll: true })
        // 定位首篇仍保留上方日期；只对同日后续篇目滚动。
        if (leaf !== list.querySelector('[data-reading-id]')) {
          leaf.scrollIntoView({ block: 'start', inline: 'nearest' })
        }
      }
    })
  }, { flush: 'post' })

  function goBack() {
    const target = origin.value?.path ?? timeline.returnLink(date)
    if (window.history.state?.back === router.resolve(target).fullPath) router.back()
    else void router.replace(target)
  }

  function singleLink(entry: DayFocus) {
    return { path: path + '/' + entry.type + '/' + encodeURIComponent(entry.id), query: { fromDay: route.fullPath } }
  }

  function filter(types?: string, clearStage = false) {
    return router.replace({ path, query: { ...route.query, types,
      stageId: clearStage ? undefined : timeline.stageId.value,
      temporary: undefined, resumeDate: undefined, focusId: undefined, focusType: undefined,
    } })
  }

  function dayStep(delta: number) {
    const next = parseDateKey(date)
    next.setDate(next.getDate() + delta)
    return select(toDateKey(next))
  }

  let start: { x: number; y: number; at: number } | undefined
  function swipeStart(event: TouchEvent) {
    start = undefined
    const touch = event.touches[0]
    if (event.touches.length !== 1 || touch.clientX < 25 || touch.clientX > window.innerWidth - 25) return
    if ((event.target as Element).closest('a,button,textarea,input,select,pre,table,[contenteditable]')) return
    start = { x: touch.clientX, y: touch.clientY, at: event.timeStamp }
  }
  function swipeEnd(event: TouchEvent) {
    const anchor = start
    start = undefined
    if (!anchor || event.touches.length || event.type !== 'touchend' || window.getSelection()?.toString()) return
    const touch = event.changedTouches[0]
    const step = swipeStep(touch.clientX - anchor.x, touch.clientY - anchor.y, event.timeStamp - anchor.at)
    if (step === 1 && adjacent.value.next) void select(adjacent.value.next)
    if (step === -1 && adjacent.value.prev) void select(adjacent.value.prev)
  }

  return { date, timeline, origin, index, page, temporary, resume, adjacent, jump, requested, outside, surface,
    ...resource, data, loading, previewing, focused, visit, select, goBack, singleLink, filter, dayStep, swipeStart, swipeEnd }
}
