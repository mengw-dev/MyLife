<script setup lang="ts">
import type { LocationQueryRaw } from 'vue-router'
defineProps<{ active: 'month' | 'year'; query: LocationQueryRaw }>()
</script>

<template>
  <nav class="review-navigation" aria-label="回顾周期">
    <RouterLink :to="{ name: 'manage-months', query }" :aria-current="active === 'month' ? 'page' : undefined">月度</RouterLink>
    <RouterLink :to="{ name: 'manage-years', query }" :aria-current="active === 'year' ? 'page' : undefined">年度</RouterLink>
  </nav>
</template>

<style scoped>
.review-navigation { display: flex; gap: 4px; padding:4px; border-radius:12px; background:var(--bg-soft); }
a { padding: 6px 13px; border-radius: 7px; color: var(--ink-2); font: var(--type-meta); }
a[aria-current] { background: var(--surface-raised); box-shadow:var(--shadow-panel); color: var(--accent-deep); }
</style>
