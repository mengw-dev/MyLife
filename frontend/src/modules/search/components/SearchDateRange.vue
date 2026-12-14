<script setup lang="ts">
import { computed, nextTick, ref, watch } from 'vue'
import { Calendar, Close } from '@element-plus/icons-vue'
import CalendarMonth from '@/shared/components/CalendarMonth.vue'
import { todayKey, validDateKey } from '@/shared/utils/date'

type Side = 'from' | 'to'
const emit = defineEmits<{ collapsed: [] }>()
const from = defineModel<string>('from', { required: true })
const to = defineModel<string>('to', { required: true })
const sides = ['from', 'to'] as const
const labels = { from: '开始日期', to: '结束日期' }
const values = { from, to }
const active = ref<Side>()
const month = ref(todayKey().slice(0, 7))
const root = ref<HTMLElement>()
const invalid = computed(() => sides.some(side => values[side].value && !validDateKey(values[side].value)))
const reversed = computed(() => !invalid.value && from.value && to.value && from.value > to.value)

function begin(side: Side) {
  const alternate = side === 'from' ? to : from
  const date = [values[side].value, alternate.value, todayKey()].find(validDateKey)
  month.value = (date || todayKey()).slice(0, 7)
  active.value = side
}
function typeDate(side: Side, event: Event) {
  const input = event.target as HTMLInputElement
  const value = input.value.trim().replace(/[./]/g, '-').replace(/^(\d{4})(\d{2})(\d{2})$/, '$1-$2-$3')
  values[side].value = value
  if (validDateKey(value)) month.value = value.slice(0, 7)
}
async function pick(date: string) {
  const side = active.value
  if (!side) return
  values[side].value = date
  if (side === 'from') {
    active.value = 'to'
    month.value = date.slice(0, 7)
  } else {
    await nextTick()
    if (reversed.value || invalid.value || active.value !== side) return
    active.value = undefined
    await nextTick()
    root.value?.querySelector<HTMLButtonElement>('.end button')?.focus({ preventScroll: true })
  }
}
function clear(side: Side) {
  values[side].value = ''
  begin(side)
}
function close() { active.value = undefined }
defineExpose({ close })
watch([from, to], () => {
  if (!from.value && !to.value) month.value = todayKey().slice(0, 7)
})
</script>
<template>
  <div ref="root" class="search-dates">
    <div class="dates">
      <div v-for="side in sides" :key="side" :class="{end: side === 'to'}">
        <label :for="'search-'+side">{{ labels[side] }}</label>
        <div class="field" :class="{active:active === side}">
          <input :id="'search-'+side" :value="values[side].value" maxlength="10" inputmode="numeric"
            :aria-invalid="!!(reversed || (values[side].value && !validDateKey(values[side].value)))"
            autocomplete="off" placeholder="年-月-日" @input="typeDate(side, $event)"
            @focus="begin(side)" @click="active !== side && begin(side)" @keydown.down.prevent="begin(side)">
          <button v-if="values[side].value" type="button" :aria-label="'清除'+labels[side]" @click="clear(side)">
            <Close />
          </button>
          <button v-else type="button" class="calendar-toggle" :aria-label="'选择'+labels[side]"
            :aria-expanded="active === side" @click="active === side ? close() : begin(side)">
            <Calendar />
          </button>
        </div>
      </div>
    </div>
    <Transition name="unfold" @after-leave="emit('collapsed')">
      <section v-if="active" class="inline-calendar">
        <div class="hint">
          <span aria-live="polite">正在选择{{ labels[active] }}</span>
          <button type="button" @click="pick(todayKey())">今天</button>
          <button type="button" @click="close">收起</button>
        </div>
        <CalendarMonth :month="month" :from="validDateKey(from) ? from : ''" :to="validDateKey(to) ? to : ''"
          @change="month = $event" @select="pick" />
      </section>
    </Transition>
    <p v-if="reversed" class="warning" role="status">结束日期不能早于开始日期，请重新选择。</p>
    <p v-else-if="invalid" class="warning" role="status">日期请按 2026-12-31 或 20261231 格式填写。</p>
  </div>
</template>
<style scoped>
.dates { display:grid; grid-template-columns:repeat(2,minmax(0,1fr)); gap:clamp(8px,3vw,20px); }
label { display:block; font:500 14px/1.5 var(--font-sans); color:var(--ink-2); margin-bottom:6px; }
.field { display:flex; align-items:center; min-height:44px; padding-left:10px; border:1px solid var(--line-strong);
  border-radius:12px; background:var(--bg-soft); transition:border-color .16s,box-shadow .16s; }
.field:focus-within,.field.active { border-color:var(--accent); box-shadow:0 0 0 3px color-mix(in srgb,var(--accent) 12%,transparent); }
input,button { font:inherit; border:0; padding:0; color:var(--accent-deep); background:none; }
input { min-width:0; flex:1; height:42px; font-size:15px; font-variant-numeric:tabular-nums; }
input:focus-visible { outline:none; }
input::placeholder { color:var(--muted); }
button { display:grid; place-items:center; min-width:34px; min-height:34px; border-radius:9px; }
button:hover { background:color-mix(in srgb,var(--accent) 10%,transparent); }
.field button { color:var(--muted); margin-right:3px; }
.field svg { width:16px; height:16px; }
.hint { display:flex; align-items:center; gap:6px; margin-bottom:5px; color:var(--muted); font-size:13px; }
.hint span { margin-right:auto; }
.hint button { padding-inline:8px; }
.inline-calendar { margin-top:10px; }
.warning { margin:10px 0 0; color:var(--danger); font-size:13px; }
.unfold-enter-active,.unfold-leave-active { transition:opacity .16s,transform .16s; }
.unfold-enter-from,.unfold-leave-to { opacity:0; transform:translateY(-4px); }
@media(max-width:420px) {
  .field { padding-left:6px; }
  .field button { min-width:27px; margin:0; }
  input { font-size:14px; }
}
@media(max-width:355px) {
  .dates { gap:6px; }
  input { font-size:12px; }
}
@media(prefers-reduced-motion:reduce) { .unfold-enter-active,.unfold-leave-active { transition:none; } }
</style>
