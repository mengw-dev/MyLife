<script setup lang="ts">
import { useTimeline } from '../composables/useTimeline'

defineProps<{ date: string }>()
const timeline = useTimeline()
</script>

<template>
  <nav class="reading-nav" aria-label="阅读导航">
    <RouterLink :to="timeline.returnLink(date)" class="back-link"><span aria-hidden="true">←</span> 返回时间线</RouterLink>
    <div class="adjacent"><slot /></div>
  </nav>
</template>

<style scoped>
.reading-nav, .adjacent { display: flex; align-items: center; gap: 8px; flex-wrap: wrap; }
.reading-nav { justify-content: space-between; margin-bottom: clamp(22px, 5vh, 44px); }
.back-link { display: inline-flex; align-items: center; gap: 8px; padding: 8px 14px; border-radius: 24px; background: var(--accent-soft); color: var(--accent-deep); font: 500 14px/1.5 var(--font-sans); }
.back-link:hover { text-decoration: underline; text-underline-offset: 3px; }
.adjacent :deep(button), .adjacent :deep(a) { min-height: 38px; padding: 6px; border: 0; background: transparent; color: var(--ink-2); font: 14px var(--font-sans); }
.adjacent :deep(button:disabled) { opacity: .45; }
.adjacent :deep(button:hover:enabled), .adjacent :deep(a:hover) { color: var(--accent-deep); text-decoration: underline; }
</style>
