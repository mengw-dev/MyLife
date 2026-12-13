<script setup lang="ts">
import { computed, ref } from 'vue'
import AppDialog from '@/shared/components/AppDialog.vue'
import CalendarMonth from '@/shared/components/CalendarMonth.vue'
import { parseDateKey, toDateKey, todayKey } from '@/shared/utils/date'

const props = defineProps<{ from: string; to: string }>()
const emit = defineEmits<{ apply: [from: string, to: string]; close: [] }>()
const from = ref(props.from)
const to = ref(props.to)
const selectingEnd = ref(false)
const today = todayKey()
const month = ref((from.value || to.value || today).slice(0, 7))
const left = computed(() => month.value === '9999-12' ? '9999-11' : month.value)
const right = computed(() => shiftMonth(left.value, 1))

function shiftMonth(value: string, delta: number) {
  const date = parseDateKey(value + '-01')
  date.setMonth(date.getMonth() + delta)
  return toDateKey(date).slice(0, 7)
}

function selectDate(date: string) {
  if (!selectingEnd.value) {
    from.value = date
    to.value = ''
    selectingEnd.value = true
  } else {
    to.value = date
    if (from.value && from.value > to.value) [from.value, to.value] = [to.value, from.value]
    selectingEnd.value = false
  }
}

function selectRecent(period: 'week' | 'month' | 'year') {
  const start = parseDateKey(today)
  if (period === 'week') start.setDate(start.getDate() - 6)
  else if (period === 'month') start.setDate(1)
  else start.setMonth(0, 1)
  from.value = toDateKey(start)
  to.value = today
  month.value = from.value.slice(0, 7)
  selectingEnd.value = false
}
</script>

<template>
  <AppDialog visible title="选择日记日期" width="730px" @close="emit('close')">
    <div class="date-controls">
      <div class="endpoints">
        <button type="button" :aria-pressed="!selectingEnd" @click="selectingEnd = false">{{ from || '开始日期' }}</button>
        <span>至</span>
        <button type="button" :aria-pressed="selectingEnd" @click="selectingEnd = true">{{ to || '结束日期' }}</button>
      </div>
      <div class="shortcuts">
        <button type="button" @click="selectRecent('week')">最近七天</button>
        <button type="button" @click="selectRecent('month')">本月至今</button>
        <button type="button" @click="selectRecent('year')">今年至今</button>
      </div>
    </div>
    <div class="calendars">
      <CalendarMonth :month="left" :from="from" :to="to" @change="month = $event" @select="selectDate" />
      <CalendarMonth :month="right" :from="from" :to="to"
        @change="month = $event === '1000-01' ? $event : shiftMonth($event, -1)" @select="selectDate" />
    </div>
    <CalendarMonth class="compact" :month="month" :from="from" :to="to" @change="month = $event" @select="selectDate" />
    <template #footer>
      <div class="range-actions">
        <button type="button" class="clear" @click="from = ''; to = ''; selectingEnd = false">清空日期</button>
        <button type="button" class="quiet-button" @click="emit('close')">取消</button>
        <button type="button" class="primary-link" @click="emit('apply', from, to)">应用筛选</button>
      </div>
    </template>
  </AppDialog>
</template>

<style scoped>
.date-controls, .endpoints, .shortcuts, .range-actions { display: flex; align-items: center; gap: 8px; }
.date-controls { justify-content: space-between; flex-wrap: wrap; margin-bottom: 18px; }
.endpoints { font-size: 12px; color: var(--muted); }
.date-controls button, .clear {
  border: 0; background: none; padding: 6px; min-height: 38px;
  color: var(--accent-deep); border-radius: 9px; font: var(--type-meta);
}
.endpoints button { min-width: 108px; background: var(--bg); color: var(--ink-2); font-variant-numeric: tabular-nums; }
.endpoints button[aria-pressed=true] { box-shadow: inset 0 0 0 1px var(--accent); }
.date-controls button:hover, .endpoints button[aria-pressed=true], .clear:hover { background: var(--accent-soft); color: var(--accent-deep); }
.calendars { display: grid; grid-template-columns: 1fr 1fr; gap: 32px; }
.compact { display: none; }
.range-actions { padding-top: 14px; border-top: 1px solid var(--line); }
.clear { margin-right: auto; }
@media (max-width: 690px) {
  .calendars { display: none; }
  .compact { display: block; }
  .date-controls { gap: 4px; justify-content: center; margin-bottom: 6px; }
  .range-actions button { padding-inline: 10px; }
}
</style>
