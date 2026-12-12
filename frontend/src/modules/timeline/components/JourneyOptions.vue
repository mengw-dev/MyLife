<script setup lang="ts">
import { ref, watch } from 'vue'
import LifeStageSelect from '@/modules/life-stage/components/LifeStageSelect.vue'
import AppPopover from '@/shared/components/AppPopover.vue'
import { validDateKey } from '@/shared/utils/date'
import RecordKind from '@/shared/components/RecordKind.vue'
import { ENTRY_TYPES } from '../types/timeline'
const props = defineProps<{ visible: boolean; types?: string; stageId?: string; currentDate: string; busy: boolean; error: string; eventYear?: number }>()
const emit = defineEmits<{ 'update:visible': [value: boolean]; filter: [types?: string]; stage: [stageId: string]; locate: [date: string]; overview: []; recent: []; events: [] }>()
const date = ref('')
watch(() => props.visible, value => { if (value) date.value = props.currentDate })
function submitDateNavigation() { if (validDateKey(date.value)) emit('locate', date.value) }
</script>
<template>
  <AppPopover :model-value="visible" title="浏览选项" @update:model-value="emit('update:visible', $event)">
    <template #trigger>浏览选项<span v-if="types || stageId"> · 已筛选</span></template>
    <div class="journey-options">
      <fieldset><legend>内容类型</legend><div class="segments">
        <button type="button" :aria-pressed="!types" @click="emit('filter', undefined)">全部</button>
        <button v-for="type in ENTRY_TYPES" :key="type" type="button" :aria-pressed="types?.split(',').includes(type) ?? false" @click="emit('filter', type)"><RecordKind :type="type" /></button>
      </div></fieldset>
      <LifeStageSelect v-if="visible" :model-value="stageId ?? ''" empty-label="全部阶段"
        @update:model-value="emit('stage', $event)" />
      <form @submit.prevent="submitDateNavigation"><label for="journey-date">指定日期</label><input id="journey-date" v-model="date" type="date" min="1000-01-01" max="9999-12-31" required><button type="submit" class="primary-link" :disabled="!validDateKey(date) || busy">定位</button></form>
      <p v-if="error" role="alert" class="option-error">{{ error }}</p>
      <p v-if="busy" role="status" class="option-status">正在定位你的记录…</p>
      <footer><button v-if="eventYear" type="button" @click="emit('events')">{{ eventYear }} 年事件</button><button type="button" :disabled="busy" @click="emit('overview')">全览时间线</button><button type="button" :disabled="busy" @click="emit('recent')">回到最近记录</button></footer>
      <div class="reading-options"><slot /></div>
    </div>
  </AppPopover>
</template>
<style scoped>
.journey-options { display:grid; gap:22px; }fieldset { min-width:0; margin:0; padding:0; border:0; }legend,label { font-size:12px; color:var(--muted); margin-bottom:9px; display:block; }
.segments { display:grid; grid-template-columns:repeat(2,minmax(0,1fr)); background:var(--bg); padding:4px; border-radius:9px; gap:2px; }.segments button { min-height:36px; padding:5px 3px; border:0; border-radius:7px; background:none; font:500 12px var(--font-sans); color:var(--muted); white-space:nowrap; }.segments button[aria-pressed=true] { color:var(--accent-deep); background:var(--accent-soft); }
form { display:grid; grid-template-columns:1fr auto; gap:10px; }form label { grid-column:1/-1; }form label { margin:0; }form input { width:100%; min-width:0; height:44px; padding:8px 12px; border:1px solid var(--line); border-radius:8px; background:var(--bg); color:var(--ink); font:14px var(--font-sans); color-scheme:inherit; }form button { grid-column:2; min-width:60px; min-height:38px; border-radius:8px; }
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
