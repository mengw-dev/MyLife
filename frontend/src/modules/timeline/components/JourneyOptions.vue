<script setup lang="ts">
import { ref, watch } from 'vue'
import AppPopover from '@/shared/components/AppPopover.vue'
import { validDateKey } from '@/shared/utils/date'
import { ENTRY_TYPES, ENTRY_LABELS } from '../types/timeline'
const props = defineProps<{ visible: boolean; types?: string; currentDate: string; busy: boolean; error: string }>()
const emit = defineEmits<{ 'update:visible': [value: boolean]; filter: [types?: string]; locate: [date: string]; overview: []; recent: [] }>()
const date = ref('')
watch(() => props.visible, value => { if (value) date.value = props.currentDate })
function locate() { if (validDateKey(date.value)) emit('locate', date.value) }
</script>
<template>
  <AppPopover :model-value="visible" title="筛选与定位" @update:model-value="emit('update:visible', $event)">
    <div class="journey-options">
      <fieldset><legend>内容类型</legend><div class="segments">
        <button type="button" :aria-pressed="!types" @click="emit('filter', undefined)">全部</button>
        <button v-for="type in ENTRY_TYPES" :key="type" type="button" :aria-pressed="types?.split(',').includes(type) ?? false" @click="emit('filter', type)">{{ ENTRY_LABELS[type] }}</button>
      </div></fieldset>
      <form @submit.prevent="locate"><label for="journey-date">指定日期</label><input id="journey-date" v-model="date" type="date" min="1000-01-01" max="9999-12-31" required><button type="submit" class="primary-link" :disabled="!validDateKey(date) || busy">前往 <span aria-hidden="true">↗</span></button></form>
      <p v-if="error" role="alert" class="option-error">{{ error }}</p>
      <p v-if="busy" role="status" class="option-status">正在定位你的记录…</p>
      <footer><button type="button" :disabled="busy" @click="emit('overview')">查看全部记录</button><button type="button" :disabled="busy" @click="emit('recent')">回到最近记录</button></footer>
    </div>
  </AppPopover>
</template>
<style scoped>
.journey-options { display:grid; gap:22px; }fieldset { min-width:0; margin:0; padding:0; border:0; }legend,label { font-size:12px; color:var(--muted); margin-bottom:9px; display:block; }
.segments { display:grid; grid-template-columns:repeat(3,1fr) 1.4fr; background:var(--bg); padding:4px; border-radius:9px; gap:2px; }.segments button { min-height:36px; padding:5px 3px; border:0; border-radius:7px; background:none; font:500 12px var(--font-sans); color:var(--muted); white-space:nowrap; }.segments button[aria-pressed=true] { color:var(--accent-deep); background:var(--accent-soft); }
form { display:grid; grid-template-columns:1fr auto; gap:10px; }form label,form input { grid-column:1/-1; }form label { margin:0; }form input { width:100%; min-width:0; height:44px; padding:8px 12px; border:1px solid var(--line); border-radius:8px; background:var(--bg); color:var(--ink); font:14px var(--font-sans); color-scheme:inherit; }form button { grid-column:2; min-width:86px; min-height:38px; border-radius:8px; }
footer { display:flex; align-items:center; justify-content:space-between; gap:8px; padding-top:14px; border-top:1px solid var(--line); }footer button { background:none; border:0; color:var(--accent-deep); font:12px var(--font-sans); min-height:36px; padding:4px; }button:disabled { opacity:.5; cursor:not-allowed; }.option-error { color:var(--danger); font-size:12px; }.option-status { color:var(--muted); font-size:12px; }
</style>
