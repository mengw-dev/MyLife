<script setup lang="ts">
import { computed, ref } from 'vue'
import { useAuthStore } from '@/stores/auth'
import { useResource } from '@/shared/composables/useResource'
import { fetchDayDetail, fetchMonthDetail, fetchTimelineYears, fetchYearDetail } from '../api/timeline.api'
import { useTimelineStore } from '../stores/timeline'
import type { TimelineDayOverview, TimelinePeriodOverview } from '../types/timeline'
import { calendar, dayNumber, period, type JourneyLevel } from '../utils/journeyTime'
import { buildJourneyMemory } from '../utils/journeyMemory'
import { neighboringPeriods, projectEditedDay, type TimelineEdit } from '../utils/preview'
import { journeyReduced, setPreviewWeather, showPreviewWeather } from '../composables/useJourneyPreferences'
import DiaryPreviewScenery from './DiaryPreviewScenery.vue'
import CurvedJourney from './CurvedJourney.vue'

const props = defineProps<{ edit: TimelineEdit; heading?: string }>()
const weather = computed(() => {
  const edit = props.edit
  return edit.level === 'day' && edit.type === 'diary' ? edit.weatherCode : null
})
const auth = useAuthStore()
const timeline = useTimelineStore()
const width = ref(420)
const level = computed(() => props.edit.level)
const center = computed(() => dayNumber(props.edit.date))
const origin = computed(() => props.edit.level === 'day' ? props.edit.originDate : undefined)
const position = computed(() => ({
  center: center.value,
  scale: width.value / (3 * (level.value === 'year' ? 365 : level.value === 'month' ? 30.5 : 1)),
}))
const { data, loading, error, retry } = useResource(async () => {
  void auth.generation
  void timeline.revision
  const selectedLevel = level.value
  const target = center.value
  const original = origin.value
  const rows = new Map<string, TimelinePeriodOverview>()
  if (!Number.isFinite(target)) return { rows, days: [] }
  const periods = neighboringPeriods(target, selectedLevel)
  const years = [...new Set(periods.map(p => calendar(p.start).year))]
  if (selectedLevel === 'year') {
    const result = await fetchTimelineYears(undefined, years[0], years[years.length - 1])
    for (const row of result) rows.set(String(row.year), row)
  } else if (selectedLevel === 'month') {
    const result = await Promise.all(years.map(year => fetchYearDetail(year)))
    for (const year of result) for (const row of year.months) {
      rows.set(year.year + '-' + String(row.month).padStart(2, '0'), row)
    }
  } else {
    const months = [...new Set(periods.map(p => p.key.slice(0, 7)))]
    const affected = periods.filter(p => p.start === target || p.key === original)
    const [overview, days] = await Promise.all([
      Promise.all(months.map(key => fetchMonthDetail(Number(key.slice(0, 4)), Number(key.slice(5))))),
      Promise.all(affected.map(p => fetchDayDetail(p.key, { pageSize: 2 }))),
    ])
    for (const month of overview) for (const row of month.days) rows.set(row.date, row)
    return { rows, days }
  }
  return { rows, days: [] }
})

function memory(day: number, nodeLevel: JourneyLevel) {
  const key = period(day, nodeLevel).key
  const edit = props.edit
  const saved = data.value?.rows.get(key)
  let row = saved
  if (edit.dirty && nodeLevel === edit.level && data.value) {
    if (edit.level === 'day') {
      const details = data.value.days.find(item => item.date === key)
      if (details) row = projectEditedDay(details, edit, saved?.preview, saved as TimelineDayOverview | undefined)
    } else if (day === center.value) {
      const profile = {
        diaryCount: 0, studyCount: 0, eventCount: 0, hasRecords: false, ...saved,
        title: edit.title.trim() || null, coverMediaId: edit.coverMediaId ?? null,
        summary: edit.content.trim() || null, hasSummary: !!edit.content.trim(),
      }
      row = profile
    }
  }
  return buildJourneyMemory(day, nodeLevel, loading.value ? 'loading' : error.value ? 'error' : 'ready', row)
}
const focused = computed(() => Number.isFinite(center.value) ? memory(center.value, level.value) : null)
// 有照片时天气只在照片内出现；纯文字日记沿用原有的写作氛围预览。
const showBackdrop = computed(() => weather.value && focused.value?.weatherCode === weather.value
  && !neighboringPeriods(center.value, 'day').some(p => memory(p.start, 'day').cover))
</script>

<template>
  <figure class="timeline-preview">
    <figcaption>
      <div v-if="heading || (level === 'day' && focused)" class="weather-control">
        <strong v-if="heading">{{ heading }}</strong>
        <button v-if="level === 'day' && focused" type="button" role="switch" aria-label="预览天气动效"
          :aria-checked="showPreviewWeather && !journeyReduced" :disabled="journeyReduced"
          @click="setPreviewWeather(!showPreviewWeather)">
          {{ journeyReduced ? '已减少动效' : '天气动效' }} <i aria-hidden="true" />
        </button>
      </div>
      <div class="preview-date">
        <span>{{ focused?.label ?? '请选择有效日期' }}</span>
        <small v-if="edit.uncertain">保存结果待确认</small>
        <small v-else-if="edit.dirty">未保存</small>
      </div>
    </figcaption>
    <div v-if="focused" role="img" :aria-label="focused.label + '，' + focused.title">
      <CurvedJourney :position="position" :preview-level="level" :memory="memory" @resize="width = $event || width">
        <template v-if="weather && showBackdrop" #scenery>
          <DiaryPreviewScenery :weather="weather" :month="calendar(center).month" />
        </template>
      </CurvedJourney>
    </div>
    <p v-if="edit.level === 'day' && edit.type === 'diary' && !edit.id && !edit.title?.trim()" class="title-hint">
      留空标题时，会用正文的第一句话作为标题。
    </p>
    <p v-if="edit.level === 'month' && !edit.coverMediaId && focused?.cover" class="title-hint">
      未指定封面，年鉴会显示本月记录里的照片。
    </p>
    <p v-if="focused && loading" role="status">正在读取相邻记录…</p>
    <p v-else-if="error" role="alert">暂时无法读取时间线。<button type="button" class="quiet-button" @click="retry">重试</button></p>
  </figure>
</template>

<style scoped>
.weather-control { display:flex; align-items:center; flex-wrap:wrap; }
.weather-control strong { color:var(--warm); font:600 13px/1.5 var(--font-sans); letter-spacing:.08em; }
.weather-control button { margin-inline-start:auto; }
.weather-control button {
  display:flex;
  align-items:center;
  gap:8px;
  min-height:44px;
  padding:0;
  background:none;
  border:none;
  color:var(--ink-2);
  font:var(--type-meta);
}
.weather-control i {
  width:34px;
  padding:3px;
  background:var(--muted);
  border-radius:14px;
}
.weather-control i::before {
  content:'';
  display:block;
  width:14px;
  height:14px;
  border-radius:50%;
  background:var(--surface);
}
button[aria-checked=true] i { background:var(--accent); }
button[aria-checked=true] i::before { transform:translateX(14px); }
.timeline-preview { margin:0; min-width:0; }
.preview-date { display:flex; align-items:center; justify-content:space-between; gap:8px; margin:0 0 8px; color:var(--ink); font:550 14px/1.55 var(--font-serif); }
small, p { color:var(--muted); font:var(--type-meta); }
p { margin:8px 0 0; }
.timeline-preview :deep(.journey-shell) { zoom:.78; }
.title-hint { border-top:1px solid var(--line); padding-top:12px; line-height:1.8; }
</style>
