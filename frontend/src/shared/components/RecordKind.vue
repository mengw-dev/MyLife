<script setup lang="ts">
import { ENTRY_LABELS, type EntryType } from '@/modules/timeline/types/timeline'
defineProps<{ type: EntryType; iconOnly?: boolean }>()
</script>

<template>
  <span class="kind" :class="type" :aria-label="iconOnly ? ENTRY_LABELS[type] : undefined" :title="ENTRY_LABELS[type]">
    <svg viewBox="0 0 20 20" aria-hidden="true" fill="none" stroke="currentColor" stroke-width="1.5" stroke-linecap="round" stroke-linejoin="round">
      <path v-if="type === 'diary'" d="M6 3h9v14H6a2 2 0 0 1-2-2V5a2 2 0 0 1 2-2Zm1 0v14m3-9h3"/>
      <path v-else-if="type === 'study'" d="M2 4c3-1 5 0 8 2 3-2 5-3 8-2v11c-3-1-5 0-8 2-3-2-5-3-8-2Zm8 2v11"/>
      <path v-else d="M5 17V3c3-2 6 3 10 0v8c-4 3-7-2-10 0"/>
    </svg><template v-if="!iconOnly">{{ ENTRY_LABELS[type] }}</template>
  </span>
</template>

<style scoped>
.kind { display:inline-flex; align-items:center; gap:4px; font:600 12px/1.5 var(--font-sans); white-space:nowrap; }
.kind svg { width:16px; height:16px; flex:none; }
.diary { color:var(--mark-diary); }
.study { color:var(--mark-study); }
.event { color:var(--mark-event); background:color-mix(in srgb,var(--mark-event) 10%,transparent); border-radius:4px; padding:1px 5px; }
</style>
