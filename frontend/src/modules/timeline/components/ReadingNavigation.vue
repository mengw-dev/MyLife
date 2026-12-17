<script setup lang="ts">
import { useTimeline } from '../composables/useTimeline'

defineProps<{ date: string; single?: boolean }>()
const timeline = useTimeline()
</script>

<template>
  <nav class="reading-nav" aria-label="阅读导航">
    <template v-if="single">
      <slot />
      <RouterLink :to="timeline.returnLink(date)" class="timeline-link">查看岁月长卷 ↗</RouterLink>
    </template>
    <RouterLink v-else :to="timeline.returnLink(date)" class="back-link"><span aria-hidden="true">←</span> {{ timeline.departure.value ? '回到刚才' : '返回长卷' }}</RouterLink>
    <div v-if="!single" class="adjacent"><slot /></div>
  </nav>
</template>

<style scoped>
.reading-nav, .adjacent { display: flex; align-items: center; gap: 8px; flex-wrap: wrap; }
.reading-nav { justify-content:space-between; margin-bottom:clamp(22px,4vh,36px); }
.back-link { display:inline-flex; align-items:center; gap:7px; min-height:40px; padding:8px 14px; border:1px solid var(--line); border-radius:999px; background:var(--surface); color:var(--ink-2); font:550 13px/1.5 var(--font-sans); transition:all var(--dur) var(--ease); }
.back-link:hover { color:var(--accent-deep); border-color:var(--accent); transform:translateX(-2px); }
.adjacent:has(button + button) { gap:2px; padding:2px; border:1px solid var(--line); border-radius:10px; background:var(--surface); }
.adjacent :deep(button), .adjacent :deep(a) { min-height: 40px; padding: 6px 10px; border: 0; border-radius:7px; background: transparent; color: var(--ink-2); font: 14px var(--font-sans); }
.adjacent :deep(button:disabled) { opacity: .45; }
.adjacent :deep(button:is(:hover,:focus-visible):enabled), .adjacent :deep(a:is(:hover,:focus-visible)) { background: var(--accent-soft); color: var(--accent-deep); }
.timeline-link { font:var(--type-meta); color:var(--muted); display:flex; align-items:center; min-height:44px; }
@media(max-width:520px) { .reading-nav:has(.timeline-link) { flex-direction:row; gap:6px; flex-wrap:wrap; } }
</style>
