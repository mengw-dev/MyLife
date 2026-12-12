<script setup lang="ts">
import RecordKind from '@/shared/components/RecordKind.vue'
import { ENTRY_TYPES } from '../types/timeline'
defineProps<{ types?: string }>()
defineEmits<{ change: [types?: string] }>()
</script>

<template>
  <div class="timeline-filter" role="group" aria-label="按记录类型筛选">
    <button type="button" :aria-pressed="!types" @click="$emit('change', undefined)">全部</button>
    <button v-for="type in ENTRY_TYPES" :key="type" type="button"
      :aria-pressed="types?.split(',').includes(type) ?? false"
      @click="$emit('change', type)"><RecordKind :type="type" /></button>
  </div>
</template>

<style scoped>
.timeline-filter { display: flex; flex-wrap: wrap; gap: 4px 12px; }
button { min-height: 36px; border:0; border-bottom:2px solid transparent; background: transparent; color: var(--muted); padding:5px 2px; display:inline-flex; align-items:center; white-space: nowrap; }
button:hover { color: var(--ink); background: var(--bg-soft); }
button[aria-pressed="true"] { color: var(--accent-deep); border-color: var(--accent); font-weight: 600; }
</style>
