<script setup lang="ts">
import { computed } from 'vue'
import { usePageIndex } from '@/modules/yearbook/pageIndex'
import { periodRecordSearch } from '../utils/reviewPeriod'

const props = defineProps<{ year: number; month?: number }>()
const { dates, loading, error, retry } = usePageIndex()
const days = computed(() => dates.value.filter(date =>
  date.startsWith(props.year + '-') && (!props.month || Number(date.slice(5, 7)) === props.month)))
const months = computed(() => {
  const counts = Array<number>(12).fill(0)
  for (const date of days.value) counts[Number(date.slice(5, 7)) - 1]++
  return counts
})
const first = computed(() => new Date(props.year, (props.month ?? 1) - 1, 1).getDay())
const length = computed(() => new Date(props.year, props.month ?? 1, 0).getDate())
function key(day: number) {
  return [props.year, String(props.month).padStart(2, '0'), String(day).padStart(2, '0')].join('-')
}
</script>

<template>
  <aside class="calendar" aria-label="记录分布">
    <button v-if="error" type="button" class="quiet-button" @click="retry">重新读取记录日期</button>
    <p v-else-if="loading">正在整理记录日期…</p>
    <template v-else>
      <p>共 <strong>{{ days.length }}</strong> 天有记录</p>
      <div v-if="month" class="days">
        <span v-for="label in '日一二三四五六'" :key="label">{{ label }}</span>
        <span v-for="n in first" :key="'pad-' + n" />
        <template v-for="day in length" :key="day">
          <RouterLink v-if="days.includes(key(day))" :to="{ name:'timeline-day', params:{ date:key(day) }, query:{ source:'review', back:$route.fullPath } }">{{ day }}</RouterLink>
          <span v-else>{{ day }}</span>
        </template>
      </div>
      <div v-else class="months">
        <template v-for="(count, index) in months" :key="index">
          <RouterLink v-if="count" :to="periodRecordSearch(year, index + 1)">{{ index + 1 }} 月<small>{{ count }} 天</small></RouterLink>
          <span v-else>{{ index + 1 }} 月</span>
        </template>
      </div>
    </template>
  </aside>
</template>

<style scoped>
.calendar { min-width:0; color:var(--muted); font:var(--type-meta); text-align:center; }
p { margin:0 0 12px; }
strong { color:var(--warm); font:600 23px var(--font-numeral); }
.days,.months { display:grid; gap:4px; grid-template-columns:repeat(7,minmax(0,1fr)); }
.months { grid-template-columns:repeat(3,minmax(0,1fr)); gap:8px; }
a,span { display:grid; place-items:center; min-height:32px; border-radius:8px; }
.months :is(a,span) { min-height:54px; padding:6px; }
a { background:var(--accent-soft); color:var(--ink); }
a:hover { box-shadow:inset 0 0 0 1px var(--accent); }
small { color:var(--accent-deep); font-weight:400; }
</style>
