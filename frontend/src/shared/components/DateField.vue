<script setup lang="ts">
import { computed, ref, watch } from 'vue'
import { Calendar } from '@element-plus/icons-vue'
import AppDialog from './AppDialog.vue'
import CalendarMonth from './CalendarMonth.vue'
import { todayKey, validDateKey } from '@/shared/utils/date'

const props = defineProps<{
  id?: string
  label: string
  placeholder?: string
  min?: string
  max?: string
  disabled?: boolean
  required?: boolean
  inline?: boolean
}>()
const date = defineModel<string>({ required: true })
const open = ref(false)
const month = ref('')
const typed = ref('')
const today = ref('')
const trigger = ref<HTMLButtonElement>()
const normalized = computed(() => typed.value.trim().replace(/[./]/g, '-')
  .replace(/^(\d{4})(\d{2})(\d{2})$/, '$1-$2-$3'))

function problem(value: string) {
  if (!validDateKey(value)) return '请输入有效日期，例如 2026-12-31 或 20261231。'
  if (props.min && value < props.min) return '日期不能早于 ' + props.min + '。'
  if (props.max && value > props.max) return '日期不能晚于 ' + props.max + '。'
  return ''
}

function show() {
  today.value = todayKey()
  typed.value = date.value
  const initial = [date.value, today.value, props.min, props.max].find(d => d && !problem(d))
  month.value = (initial || today.value).slice(0, 7)
  open.value = true
}

function choose(value: string) {
  if (!open.value || props.disabled || trigger.value?.matches(':disabled')) return
  if (value ? problem(value) : props.required) return
  date.value = value
  open.value = false
}

// 输入中的半截日期不得写入草稿、预览或提交参数。
watch(normalized, value => {
  if (!problem(value)) month.value = value.slice(0, 7)
})
watch(() => props.disabled, disabled => { if (disabled) open.value = false })
</script>

<template>
  <button :id="id" ref="trigger" type="button" class="date-trigger" :class="{ inline, empty: !date }"
    :aria-label="label + '：' + (date || '未选择')" aria-haspopup="dialog"
    :aria-expanded="open" :disabled="disabled" @click="show">
    <span>{{ date ? date.replaceAll('-', '/') : placeholder || '选择日期' }}</span>
    <Calendar aria-hidden="true" />
  </button>
  <AppDialog :visible="open" :title="label" :icon="Calendar" width="406px" @close="open = false">
    <div class="date-panel">
      <CalendarMonth :month="month" :from="problem(normalized) ? '' : normalized"
        :min-date="min" :max-date="max" @change="month = $event" @select="choose" />
      <div class="date-edit">
        <input v-model="typed" :aria-label="'手动输入' + label" inputmode="numeric" autocomplete="off"
          placeholder="年-月-日" maxlength="10" :aria-invalid="!!typed && !!problem(normalized)"
          @focus="($event.target as HTMLInputElement).select()" @keydown.enter.prevent="!problem(normalized) && choose(normalized)">
        <button type="button" class="apply-date" :disabled="!!problem(normalized)" @click="choose(normalized)">确定</button>
      </div>
      <p v-if="typed && problem(normalized)" role="status">{{ problem(normalized) }}</p>
    </div>
    <template #footer>
      <button v-if="!required" type="button" class="date-action clear" :disabled="!date" @click="choose('')">清除</button>
      <button type="button" class="date-action" :disabled="!!problem(today)" @click="choose(today)">今天</button>
      <button type="button" class="quiet-button" @click="open = false">取消</button>
    </template>
  </AppDialog>
</template>

<style scoped>
.date-trigger {
  display:flex; align-items:center; justify-content:space-between; gap:6px;
  width:100%; min-width:0; min-height:44px; padding:6px 11px; color:var(--ink);
  background:var(--bg-soft); border:1px solid var(--line-strong); border-radius:var(--radius);
  font:500 15px/1.5 var(--font-sans); font-variant-numeric:tabular-nums;
}
.date-trigger span { overflow:hidden; text-overflow:ellipsis; white-space:nowrap; }
.date-trigger svg { flex:none; width:17px; height:17px; color:var(--muted); }
.date-trigger.empty { color:var(--muted); font-weight:400; }
.date-trigger.inline { width:auto; gap:12px; padding:0; color:var(--warm); background:none; border:0; font-weight:600; }
.date-trigger:not(:disabled):hover { border-color:var(--accent); }
.date-trigger:not(:disabled):hover svg { color:var(--accent-deep); }
button:disabled { opacity:.5; cursor:default; }
.date-panel { color:var(--ink); }
.date-edit { margin-top:14px; display:flex; align-items:center; gap:10px; }
.date-edit input {
  flex:1; min-width:0; height:42px; padding-inline:12px; border:1px solid var(--line-strong);
  border-radius:12px; color:var(--ink); background:var(--bg-soft);
  font:500 16px/1.5 var(--font-sans); font-variant-numeric:tabular-nums;
}
.date-edit input:focus-visible, button:focus-visible { outline:2px solid var(--accent); outline-offset:2px; }
.date-edit input[aria-invalid=true] { border-color:var(--danger); }
.date-panel p { margin:8px 0 0; color:var(--danger); font-size:13px; }
.apply-date, .date-action {
  padding:0 14px; min-height:42px; border:0; border-radius:12px;
  background:none; font:500 14px/1.5 var(--font-sans); color:var(--accent-deep);
}
.apply-date, .date-action:hover:not(:disabled) { background:var(--accent-soft); }
.apply-date:hover:not(:disabled) { background:var(--accent); color:var(--on-accent); }
.clear { margin-right:auto; }
@media (max-width:400px) {
  .date-trigger:not(.inline) { font-size:14px; padding-inline:7px; gap:4px; }
  .date-action { padding-inline:9px; }
}
</style>
