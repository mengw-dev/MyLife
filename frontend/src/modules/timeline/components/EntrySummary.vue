<script setup lang="ts">
import { ENTRY_LABELS, type TimelineEntrySummary } from '../types/timeline'
import { useTimeline } from '../composables/useTimeline'
defineProps<{ entry: TimelineEntrySummary; showDate?: boolean }>()
const timeline = useTimeline()
</script>

<template>
  <RouterLink class="summary-row" :to="timeline.entryLink(entry)">
    <div class="summary-copy">
      <p v-if="showDate" class="folio-kicker">{{ entry.date.slice(5).replace('-', ' / ') }}</p>
      <h3>{{ entry.title || ENTRY_LABELS[entry.type] + '记录' }}</h3>
      <p v-if="entry.snippet" class="summary-snippet">{{ entry.snippet }}</p>
    </div>
    <span aria-hidden="true" class="summary-arrow">↗</span>
  </RouterLink>
</template>

<style scoped>
.summary-row { display: flex; align-items: start; justify-content: space-between; gap: 12px; color: var(--ink); border-bottom: 1px solid var(--line); padding: 16px 6px; overflow-wrap: anywhere; }
.summary-row:hover { color: var(--accent-deep); background: var(--bg-soft); }
.summary-copy h3 { font-size: 17px; }
.summary-snippet { margin-top: 5px; color: var(--muted); line-height: 1.65; }
.summary-arrow { color: var(--accent-deep); }
</style>
