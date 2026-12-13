<script setup lang="ts">
import { nextTick, ref, watch } from 'vue'
import type { LifeStage } from '@/shared/types/entities'
import LifeStageSelect from '@/modules/life-stage/components/LifeStageSelect.vue'
import SceneMotionSwitch from './scenery/SceneMotionSwitch.vue'
import AppPopover from '@/shared/components/AppPopover.vue'
import CalendarMonth from '@/shared/components/CalendarMonth.vue'
import { todayKey } from '@/shared/utils/date'
import type { JourneyRange } from '../utils/journeyTime'
import RecordKind from '@/shared/components/RecordKind.vue'
import { ENTRY_TYPES } from '../types/timeline'
const props = defineProps<{ visible: boolean; range: JourneyRange; types?: string; stageId?: string; currentDate: string; busy: boolean; error: string; eventYear?: number }>()
const emit = defineEmits<{ 'update:visible': [value: boolean]; filter: [types?: string]; stage: [stage?: LifeStage]; locate: [date: string]; overview: []; recent: []; events: [] }>()
const month = ref('')
const toggle = ref<HTMLButtonElement>()
watch(() => props.visible, () => { month.value = '' })
async function togglePicker() {
  month.value = month.value ? '' : props.currentDate.slice(0, 7)
  await nextTick()
  toggle.value?.focus()
}
</script>
<template>
  <AppPopover :model-value="visible" :title="month ? '定位日期' : '浏览选项'" @update:model-value="emit('update:visible', $event)">
    <template #trigger>浏览选项<span v-if="types || stageId"> · 已筛选</span></template>
    <div v-if="month" class="picker">
      <CalendarMonth :month="month" :from="currentDate" :first-year="range.firstYear" :last-year="range.lastYear"
        @change="month = $event" @select="emit('locate', $event)" />
      <div class="picker-actions">
        <button ref="toggle" type="button" class="quiet-button" @click="togglePicker">‹ 返回</button>
        <span>{{ range.firstYear }} — {{ range.lastYear }}</span>
        <button type="button" class="primary-link" @click="emit('locate', todayKey())">今天</button>
      </div>
    </div>
    <div v-else class="journey-options">
      <SceneMotionSwitch />
      <fieldset><legend>内容类型</legend><div class="segments">
        <button type="button" :aria-pressed="!types" @click="emit('filter', undefined)">全部</button>
        <button v-for="type in ENTRY_TYPES" :key="type" type="button" :aria-pressed="types?.split(',').includes(type) ?? false" @click="emit('filter', type)"><RecordKind :type="type" /></button>
      </div></fieldset>
      <LifeStageSelect v-if="visible" :model-value="stageId ?? ''" empty-label="全部阶段"
        @select="emit('stage', $event)" />
      <button ref="toggle" type="button" class="pick-date" :disabled="busy" @click="togglePicker">
        <span>定位日期</span><strong>{{ currentDate.replaceAll('-', ' / ') }}</strong><span aria-hidden="true">›</span>
      </button>
      <p v-if="error" role="alert" class="option-error">{{ error }}</p>
      <p v-if="busy" role="status" class="option-status">正在定位你的记录…</p>
      <footer><button v-if="eventYear" type="button" @click="emit('events')">{{ eventYear }} 年事件</button><button type="button" :disabled="busy" @click="emit('overview')">全览时间线</button><button type="button" :disabled="busy" @click="emit('recent')">回到最近记录</button></footer>
      <div class="reading-options"><slot /></div>
    </div>
  </AppPopover>
</template>
<style scoped>
.journey-options { display:grid; gap:18px; }fieldset { min-width:0; margin:0; padding:0; border:0; }legend,label { font-size:12px; color:var(--muted); margin-bottom:9px; display:block; }
.segments { display:grid; grid-template-columns:repeat(2,minmax(0,1fr)); background:var(--bg); padding:4px; border-radius:9px; gap:2px; }.segments button { min-height:36px; padding:5px 3px; border:0; border-radius:7px; background:none; font:500 12px var(--font-sans); color:var(--muted); white-space:nowrap; }.segments button[aria-pressed=true] { color:var(--accent-deep); background:var(--accent-soft); }
.pick-date, .picker-actions { display:flex; align-items:center; justify-content:space-between; gap:6px; }
.pick-date { padding:10px 14px; border-radius:12px; background:var(--bg); color:var(--ink-2); border:1px solid var(--line); font-size:14px; }
.pick-date:hover { border-color:var(--accent); }
.pick-date strong { font:600 15px var(--font-numeral); color:var(--ink); margin-left:auto; }
.pick-date span:last-child { color:var(--accent); font-size:20px; margin-left:6px; }
.picker-actions { font-size:12px; color:var(--muted); border-top:1px solid var(--line); margin-top:14px; padding-top:14px; }
footer { display:flex; align-items:center; flex-wrap:wrap; gap:8px; padding-top:14px; border-top:1px solid var(--line); }footer button { background:var(--surface); border:1px solid var(--line); border-radius:7px; color:var(--accent-deep); font:12px var(--font-sans); min-height:36px; padding:4px 9px; }button:disabled { opacity:.5; cursor:not-allowed; }.option-error { color:var(--danger); font-size:12px; }.option-status { color:var(--muted); font-size:12px; }
.reading-options { border-top: 1px solid var(--line); }
.reading-options :deep(details + details) { border-top: 1px solid var(--line); }
.reading-options :deep(details[open]) { padding-bottom: 14px; }
.reading-options :deep(summary) {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  min-height: 44px;
  padding: 6px 4px;
  cursor: pointer;
  color: var(--ink-2);
  font: 500 14px/1.5 var(--font-sans);
  list-style: none;
}
.reading-options :deep(summary::-webkit-details-marker) { display: none; }
.reading-options :deep(summary::after) {
  content: '';
  width: 7px;
  height: 7px;
  margin-right: 5px;
  border: solid var(--muted);
  border-width: 0 1.5px 1.5px 0;
  transform: rotate(-45deg);
}
.reading-options :deep(details[open] > summary::after) { transform: rotate(45deg); }
.reading-options :deep(summary:hover), .reading-options :deep(summary:focus-visible) { color: var(--accent-deep); background: var(--accent-soft); }
.segments button { min-height:44px; display:grid; place-items:center; }
footer button { min-height:40px; border-radius:999px; }
</style>
