<script setup lang="ts">
import { computed, nextTick, ref } from 'vue'
import { parseDateKey, toDateKey, todayKey } from '@/shared/utils/date'

const props = withDefaults(defineProps<{
  month: string
  from: string
  to?: string
  firstYear?: number
  lastYear?: number
  minDate?: string
  maxDate?: string
  dayDescription?: (date: string) => string
}>(), { firstYear: 1000, lastYear: 9999 })
const emit = defineEmits<{ change: [month: string]; select: [date: string] }>()
const monthMode = ref(false)
const grid = ref<HTMLElement>()
const today = todayKey()
const year = computed(() => Number(props.month.slice(0, 4)))
const monthNumber = computed(() => Number(props.month.slice(5)))
const first = computed(() => parseDateKey(props.month + '-01'))
const offset = computed(() => (first.value.getDay() + 6) % 7)
const days = computed(() => new Date(year.value, monthNumber.value, 0).getDate())
const pad = (n: number) => String(n).padStart(2, '0')
const key = (day: number) => props.month + '-' + pad(day)
const firstMonth = computed(() => props.minDate?.slice(0, 7) || props.firstYear + '-01')
const lastMonth = computed(() => props.maxDate?.slice(0, 7) || props.lastYear + '-12')

function outsideMonth(month: string) {
  return month < firstMonth.value || month > lastMonth.value
}
function outside(date: string) {
  return !!((props.minDate && date < props.minDate) || (props.maxDate && date > props.maxDate))
}
const tabDate = computed(() => [props.from, props.to, today, props.minDate, props.maxDate]
  .find(d => d?.startsWith(props.month) && !outside(d)) ?? key(1))

function step(delta: number) {
  const next = new Date(year.value, monthNumber.value - 1 + delta, 1)
  if (next.getFullYear() < props.firstYear || next.getFullYear() > props.lastYear) return
  emit('change', toDateKey(next).slice(0, 7))
}

function setYear(event: Event) {
  const input = event.target as HTMLInputElement
  const value = Number(input.value)
  if (!Number.isInteger(value) || value < Number(firstMonth.value.slice(0, 4)) || value > Number(lastMonth.value.slice(0, 4))) {
    input.value = String(year.value)
    return
  }
  const next = value + '-' + pad(monthNumber.value)
  // 跨年时如果当前月份不可用，落在该年最近的可选月份。
  emit('change', next < firstMonth.value ? firstMonth.value : next > lastMonth.value ? lastMonth.value : next)
}

async function moveFocus(event: KeyboardEvent, day: number) {
  const delta = new Map([['ArrowLeft', -1], ['ArrowRight', 1], ['ArrowUp', -7], ['ArrowDown', 7]]).get(event.key)
  if (!delta) return
  event.preventDefault()
  const next = new Date(year.value, monthNumber.value - 1, day + delta)
  if (next.getFullYear() < props.firstYear || next.getFullYear() > props.lastYear) return
  if (outside(toDateKey(next))) return
  if (next.getMonth() + 1 !== monthNumber.value) {
    emit('change', toDateKey(next).slice(0, 7))
    await nextTick()
  }
  grid.value?.querySelector<HTMLButtonElement>(`[data-date="${toDateKey(next)}"]`)?.focus()
}
</script>

<template>
  <section class="calendar-month" :aria-label="year + ' 年 ' + monthNumber + ' 月'">
    <div class="month-head">
      <button type="button" aria-label="上个月" :disabled="month === firstMonth" @click="step(-1)">‹</button>
      <div class="month-name">
        <input aria-label="年份" title="输入四位年份" inputmode="numeric" maxlength="4" :value="year"
          @focus="($event.target as HTMLInputElement).select()" @change="setYear"
          @keydown.enter.prevent="($event.target as HTMLInputElement).blur()">
        <span>年</span>
        <button type="button" :aria-expanded="monthMode" @click="monthMode = !monthMode">{{ monthNumber }} 月 <i /></button>
      </div>
      <button type="button" aria-label="下个月" :disabled="month === lastMonth" @click="step(1)">›</button>
    </div>
    <div v-if="monthMode" class="months">
      <button v-for="m in 12" :key="m" type="button" :aria-pressed="monthNumber === m"
        :disabled="outsideMonth(year + '-' + pad(m))"
        @click="step(m - monthNumber); monthMode = false">{{ m }} 月</button>
    </div>
    <div v-else ref="grid" class="days">
      <span v-for="weekday in '一二三四五六日'" :key="weekday">{{ weekday }}</span>
      <button v-for="d in days" :key="d" type="button" :data-date="key(d)" :disabled="outside(key(d))"
        :aria-label="dayDescription?.(key(d)) || key(d)" :aria-current="today === key(d) ? 'date' : undefined"
        :aria-pressed="from === key(d) || to === key(d)" :tabindex="tabDate === key(d) ? 0 : -1"
        :class="{ between: from && to && key(d) > from && key(d) < to,
          start: from && to && from < to && key(d) === from,
          end: from && to && from < to && key(d) === to }"
        :style="d === 1 ? { gridColumnStart: offset + 1 } : undefined"
        @keydown="moveFocus($event, d)" @click="emit('select', key(d))">{{ d }}<slot name="mark" :date="key(d)" /></button>
    </div>
  </section>
</template>

<style scoped>
.calendar-month { min-width: 0; color: var(--ink); font: 500 14px/1.4 var(--font-sans); }
button, input { border: none; background: none; color: inherit; font: inherit; border-radius: 10px; padding: 0; }
button { min-height: 38px; position: relative; }
button:focus-visible, input:focus-visible { outline: 2px solid var(--accent); outline-offset: -2px; z-index: 1; }
@media (pointer:coarse) { button, input { min-height:44px; } }
button:disabled { opacity: .25; cursor: default; }
button:not(:disabled):hover, input:hover, input:focus { background: var(--accent-soft); color: var(--accent-deep); }
.month-head, .month-name { display: flex; align-items: center; justify-content: space-between; }
.month-head { margin-bottom: 8px; }
.month-head > button { width: 40px; font: 26px/1 var(--font-numeral); color: var(--accent); }
.month-name { font: 600 17px/1.5 var(--font-serif); }
input { text-align: center; width: 62px; height: 36px; margin-right: 5px; font-variant-numeric: tabular-nums; background: var(--bg); }
.month-name button { min-width: 74px; margin-left: 2px; }
i { display: inline-block; width: 7px; height: 7px; border: solid currentColor; border-width: 0 1.5px 1.5px 0; transform: translateY(-4px) rotate(45deg); }
.months, .days { display: grid; grid-template-columns: repeat(7, minmax(0, 1fr)); gap: 2px 0; }
.months { grid-template-columns: repeat(3, 1fr); gap: 8px; padding: 12px 0; }
.months button { min-height: 52px; }
.days span { text-align: center; color: var(--muted); font-size: 12px; padding: 6px 0 10px; }
.start { border-start-end-radius:0; border-end-end-radius:0; }
.end { border-start-start-radius:0; border-end-start-radius:0; }
.between { border-radius: 0; background: color-mix(in srgb,var(--accent) 13%,transparent); color: var(--accent-deep); }
button[aria-current=date] { color: var(--warm); text-decoration: underline; text-underline-offset: 4px; }
button[aria-pressed=true], button[aria-pressed=true]:hover { background: var(--accent); color: var(--on-accent); }
</style>
