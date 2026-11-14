<script setup lang="ts">
import { ENTRY_TYPES, ENTRY_LABELS } from '../types/timeline'
defineProps<{ types?: string }>()
defineEmits<{ change: [types?: string] }>()
</script>

<template>
  <div class="timeline-filter" role="group" aria-label="按记录类型筛选">
    <button type="button" :aria-pressed="!types" @click="$emit('change', undefined)">全部</button>
    <button v-for="type in ENTRY_TYPES" :key="type" type="button"
      :aria-pressed="types?.split(',').includes(type) ?? false"
      @click="$emit('change', type)">{{ ENTRY_LABELS[type] }}</button>
  </div>
</template>

<style scoped>
.timeline-filter { display: flex; flex-wrap: wrap; gap: 5px; }
button { min-height: 36px; border: 1px solid transparent; border-radius: 999px; background: transparent; color: var(--muted); padding: 5px 11px; white-space: nowrap; }
button:hover { color: var(--ink); background: var(--bg-soft); }
button[aria-pressed="true"] { background: var(--accent-soft); color: var(--accent-deep); border-color: var(--line); font-weight: 600; }
</style>
