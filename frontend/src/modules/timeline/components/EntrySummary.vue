<script setup lang="ts">
import { ENTRY_LABELS, type TimelineEntrySummary } from '../types/timeline'
import { useTimeline } from '../composables/useTimeline'
import { mediaThumbnailUrl, trialIllustrationUrl } from '@/shared/utils/media'
import { onScopeDispose, ref, watch } from 'vue'

const props = defineProps<{ entry: TimelineEntrySummary; showDate?: boolean; origin?: string }>()
const excerpt = ref<HTMLElement>()
const shortened = ref(false)
const observer = new ResizeObserver(() => {
  const node = excerpt.value
  shortened.value = !!node && node.scrollHeight > node.clientHeight + 1
})
watch(excerpt, node => {
  observer.disconnect()
  if (node && props.origin) observer.observe(node)
  else shortened.value = false
})
onScopeDispose(() => observer.disconnect())
const timeline = useTimeline()
</script>

<template>
  <RouterLink class="summary-row" :to="origin ? timeline.href('/day/' + entry.date + '/' + entry.type + '/' + entry.id, { ...timeline.entryLink(entry).query, fromDay: origin }) : timeline.entryLink(entry)">
    <div class="summary-copy">
      <p v-if="showDate" class="folio-kicker">{{ entry.date.slice(5).replace('-', ' / ') }}</p>
      <h3>{{ entry.title || ENTRY_LABELS[entry.type] }}</h3>
      <p v-if="entry.snippet && entry.snippet.trim() !== entry.title" ref="excerpt" class="summary-snippet">{{ entry.snippet }}</p>
      <span v-if="shortened" class="full-text">阅读全文 ›</span>
    </div>
    <img v-if="entry.coverMediaId || entry.illustrationId" class="summary-cover" loading="lazy" alt=""
      :src="entry.coverMediaId ? mediaThumbnailUrl(entry.coverMediaId) : trialIllustrationUrl(entry.illustrationId, 'small') || undefined">
    <span v-else-if="!origin" aria-hidden="true" class="summary-arrow">↗</span>
  </RouterLink>
</template>

<style scoped>
.summary-row { display: flex; align-items: start; justify-content: space-between; gap: 12px; color: var(--ink); border-bottom: 1px solid var(--line); padding: 16px 6px; overflow-wrap: anywhere; }
.summary-row:hover { color: var(--accent-deep); background: var(--bg-soft); }
.summary-copy h3 { font-size: 17px; }
.summary-snippet { margin-top: 5px; color: var(--muted); line-height: 1.65; }
.full-text { font:var(--type-meta); color:var(--accent-deep); }
.summary-arrow { color: var(--accent-deep); }
.summary-copy { min-width:0; }
.summary-cover { width:clamp(80px,10vw,132px); aspect-ratio:1.5; object-fit:cover; border-radius:12px; }
.summary-snippet { display:-webkit-box; -webkit-line-clamp:2; -webkit-box-orient:vertical; overflow:hidden; }
@media(max-width:620px) {
  .summary-row { flex-wrap:wrap; }
  .summary-row:has(.summary-cover) .summary-copy { flex-basis:100%; }
  .summary-cover { width:110px; max-width:100%; }
}
</style>
