<script setup lang="ts">
import { computed, ref } from 'vue'
import { Calendar } from '@element-plus/icons-vue'
import AppDialog from '@/shared/components/AppDialog.vue'
import { todayKey } from '@/shared/utils/date'

const props = defineProps<{
  year: number
  month: number
  level: 'year' | 'month'
  writtenYears?: ReadonlySet<number>
  disabled?: boolean
}>()
const emit = defineEmits<{ select: [period: string]; step: [direction: -1 | 1] }>()
const open = ref(false)
const draft = ref('')
const yearValid = computed(() => /^[1-9][0-9]{3}$/.test(draft.value.trim()))
const currentYear = Number(todayKey().slice(0, 4))
const suggested = computed(() => [...new Set([props.year, currentYear, ...(props.writtenYears ?? [])])]
  .slice(0, 8).sort((a, b) => b - a))
const lowerLimit = computed(() => props.year === 1000 && (props.level === 'year' || props.month === 1))
const upperLimit = computed(() => props.year === 9999 && (props.level === 'year' || props.month === 12))
const descriptor = computed(() => props.level === 'year' ? '年份' : '月份')

function showPicker() {
  draft.value = String(props.year)
  open.value = true
}

function choose(month: number) {
  if (!yearValid.value || props.disabled) return
  open.value = false
  emit('select', draft.value.trim() + '-' + String(month).padStart(2, '0'))
}

function chooseYear(year: number) {
  draft.value = String(year)
  if (props.level === 'year') choose(props.month)
}
</script>

<template>
  <div class="review-period-bar" aria-label="切换回顾时间">
    <button type="button" class="round-control" :aria-label="level === 'year' ? '上年' : '上月'"
      :disabled="disabled || lowerLimit" @click="emit('step', -1)">‹</button>
    <button type="button" class="date-button" :aria-label="'选择' + descriptor" aria-haspopup="dialog" :aria-expanded="open"
      :disabled="disabled" @click="showPicker">
      <Calendar aria-hidden="true" />
      <span>{{ year }} 年<template v-if="level === 'month'"> {{ month }} 月</template></span>
    </button>
    <button type="button" class="round-control" :aria-label="level === 'year' ? '下年' : '下月'"
      :disabled="disabled || upperLimit" @click="emit('step', 1)">›</button>
  </div>
  <AppDialog :visible="open" :title="'选择回顾' + descriptor" width="410px" @close="open = false">
    <form id="review-picker" class="picker" @submit.prevent="choose(month)">
      <label>年份<input v-model="draft" type="text" inputmode="numeric" maxlength="4" autocomplete="off" placeholder="四位年份"
        :aria-invalid="!!draft && !yearValid"></label>
      <div class="quick-years" aria-label="常用年份">
        <button v-for="item in suggested" :key="item" type="button" :aria-pressed="level === 'month' ? draft === String(item) : undefined"
          @click="chooseYear(item)">{{ item }}<small v-if="writtenYears?.has(item)">有回顾</small></button>
      </div>
      <p v-if="!yearValid" class="hint">请输入 1000 至 9999 之间的四位年份。</p>
      <div v-if="level === 'month'" class="month-grid" aria-label="十二个月">
        <button v-for="m in 12" :key="m" type="button" :disabled="!yearValid"
          :aria-current="draft === String(year) && m === month ? 'date' : undefined" @click="choose(m)">{{ m }} 月</button>
      </div>
    </form>
    <template #footer>
      <button type="button" class="quiet-button" @click="open = false">取消</button>
      <button v-if="level === 'year'" type="submit" form="review-picker" class="primary-link" :disabled="!yearValid">前往这一年</button>
    </template>
  </AppDialog>
</template>

<style scoped>
.review-period-bar { display:flex; align-items:center; justify-content:center; gap:6px; margin:0 0 16px; }
.review-period-bar button { min-height:42px; border:1px solid var(--line); background:var(--surface); color:var(--ink); }
.round-control { width:42px; border-radius:50%; flex:none; font-size:22px; line-height:1; }
.date-button { display:flex; align-items:center; justify-content:center; gap:7px; min-width:0; border-radius:999px; padding:5px 12px; font:600 clamp(15px,2.4vw,19px)/1.5 var(--font-serif); }
.date-button svg { width:16px; flex:none; color:var(--warm); }
.date-button span { white-space:nowrap; }
.review-period-bar button:not(:disabled):hover, .picker button:not(:disabled):hover { background:var(--accent-soft); }
button:disabled { opacity:.45; }
.picker { display:grid; gap:16px; }
.picker label { display:flex; align-items:center; gap:12px; color:var(--ink-2); }
.picker input { flex:1; min-width:0; }
.quick-years { display:flex; flex-wrap:wrap; gap:6px; }
.picker button { padding:6px 10px; min-height:38px; border:1px solid var(--line); border-radius:9px; color:var(--ink-2); background:var(--bg-soft); }
.picker button:is([aria-current],[aria-pressed="true"]) { border-color:var(--accent); color:var(--accent-deep); }
.quick-years small { margin-left:5px; color:var(--warm); }
.month-grid { display:grid; grid-template-columns:repeat(3,minmax(0,1fr)); gap:7px; }
.hint { margin:0; color:var(--muted); font:var(--type-meta); }
</style>
