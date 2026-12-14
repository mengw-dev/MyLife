<script setup lang="ts">
import { computed, onScopeDispose, ref, watch } from 'vue'
import { Calendar } from '@element-plus/icons-vue'
import { useTimelineStore } from '@/modules/timeline/stores/timeline'
import { useAuthStore } from '@/stores/auth'
import { useResource } from '@/shared/composables/useResource'
import { ENTRY_LABELS, ENTRY_TYPES, type EntryType } from '@/shared/types/entry'
import { todayKey } from '@/shared/utils/date'
import AppDialog from '@/shared/components/AppDialog.vue'
import CalendarMonth from '@/shared/components/CalendarMonth.vue'
import { readLibraryCalendar, readLibraryPosition, libraryPageSize, type LibraryPosition } from './library'

const props = defineProps<{ selected: string; keyword: string; types: string }>()
const emit = defineEmits<{ close: []; locate: [date: string, page: number, clear: boolean] }>()
const auth = useAuthStore(), timeline = useTimelineStore()
const month = ref((props.selected || todayKey()).slice(0, 7))
const selected = ref(props.selected)
const missing = ref<LibraryPosition>()
const failure = ref('')
const pending = ref(false)
const cleared = ref(false)
const filtered = computed(() => !cleared.value && !!(props.keyword || props.types))
const filters = computed(() => [cleared.value ? '' : props.keyword, cleared.value ? '' : props.types] as const)
const { data, loading, error, retry } = useResource(() => {
  void timeline.revision
  void auth.generation
  return readLibraryCalendar(...filters.value, month.value)
})
const marks = computed(() => {
  const byDay = new Map<string, EntryType[]>()
  for (const { date, type } of data.value || []) {
    const types = byDay.get(date) || []
    types.push(type)
    byDay.set(date, types)
  }
  return byDay
})
function describe(date: string) {
  return [date, ...(marks.value.get(date) || []).map(type => ENTRY_LABELS[type])].join(' ')
}
let request = 0
function resetLookup() {
  request++
  pending.value = false
  missing.value = undefined
  failure.value = ''
}
onScopeDispose(resetLookup)
watch([() => timeline.revision, () => auth.generation, filters, month], resetLookup, { flush: 'sync' })
function changeMonth(value: string) { month.value = value }

async function locate(date: string, clear = false) {
  if (clear) cleared.value = true
  selected.value = date
  changeMonth(date.slice(0, 7))
  resetLookup()
  const id = request
  pending.value = true
  try {
    const result = await readLibraryPosition(...filters.value, date)
    if (id !== request) return
    if (!result.count) missing.value = result
    else emit('locate', date, Math.floor(result.offset / libraryPageSize) + 1, cleared.value)
  } catch {
    if (id === request) failure.value = '暂时未能定位，点日期再试一次。'
  } finally {
    if (id === request) pending.value = false
  }
}
</script>

<template>
  <AppDialog visible title="定位记录" :icon="Calendar" width="440px" @close="emit('close')">
    <div class="locator">
      <p v-if="filtered" class="scope">按当前筛选定位 <button @click="cleared = true">查看全部日期</button></p>
      <CalendarMonth :month="month" :from="selected" :day-description="describe"
        @change="changeMonth" @select="locate">
        <template #mark="{date}">
          <i class="marks" aria-hidden="true">
            <i v-for="kind in marks.get(date)" :key="kind" class="mark" :class="kind" />
          </i>
        </template>
      </CalendarMonth>
      <div class="legend">
        <span v-for="kind in ENTRY_TYPES" :key="kind"><i class="mark" :class="kind" />{{ ENTRY_LABELS[kind] }}</span>
      </div>
      <div aria-live="polite">
        <p v-if="failure">{{ failure }}</p>
        <div v-else-if="missing" class="nearest">
          <p>{{ filtered ? '这一天没有符合筛选的记录' : '这一天没有留下记录' }}</p>
          <button v-if="missing.previousDate" @click="locate(missing.previousDate)">‹ {{ missing.previousDate }}</button>
          <button v-if="missing.nextDate" @click="locate(missing.nextDate)">{{ missing.nextDate }} ›</button>
          <button v-if="filtered" @click="locate(selected, true)">清除筛选后重新定位</button>
        </div>
        <p v-else-if="pending">正在定位…</p>
        <p v-else-if="error">未能读取日期标记 <button @click="retry">重试</button></p>
        <p v-else-if="loading">正在读取本月标记…</p>
      </div>
    </div>
    <template #footer>
      <button class="quiet-button today" @click="locate(todayKey())">回到今天</button>
      <button class="quiet-button" @click="emit('close')">关闭</button>
    </template>
  </AppDialog>
</template>

<style scoped>
.locator { color:var(--ink-2); font-size:14px; }
.scope { display:flex; align-items:center; justify-content:space-between; margin-bottom:6px; }
.locator button { border:0; background:transparent; color:var(--accent-deep); padding:8px; border-radius:10px; }
.locator button:hover { background:var(--accent-soft); }
.locator :deep(.days button) { min-height:44px; padding-bottom:8px; }
.locator :deep(.days button[aria-pressed=true]) {
  color:var(--accent-deep); background:var(--accent-soft); box-shadow:inset 0 0 0 1.5px var(--accent);
}
.marks { position:absolute; bottom:6px; inset-inline:0; display:flex; justify-content:center; gap:4px; }
.mark { display:inline-block; width:5px; height:5px; background:currentColor; }
.diary { border-radius:50%; color:var(--mark-diary); }
.study { color:var(--mark-study); }
.event { transform:rotate(45deg); color:var(--mark-event); }
.legend { margin:12px 0 4px; padding-top:12px; border-top:1px solid var(--line); display:flex; justify-content:space-around; font-size:12px; }
.legend span { display:flex; align-items:center; gap:6px; }
.nearest { text-align:center; margin-top:12px; }
.today { margin-right:auto; }
@media(pointer:coarse) { .locator button { min-height:44px; } }
</style>
