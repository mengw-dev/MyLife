<script setup lang="ts">
defineProps<{ active: 'month' | 'year' }>()
</script>

<template>
  <nav class="review-navigation" aria-label="回顾周期">
    <RouterLink :to="{ name: 'manage-months' }" :aria-current="active === 'month' ? 'page' : undefined">月度</RouterLink>
    <RouterLink :to="{ name: 'manage-years' }" :aria-current="active === 'year' ? 'page' : undefined">年度</RouterLink>
  </nav>
</template>

<style scoped>
.review-navigation { display: flex; gap: 4px; margin-bottom: 14px; }
a { padding: 6px 13px; border-radius: 7px; color: var(--ink-2); font: var(--type-meta); }
a[aria-current] { background: var(--accent-soft); color: var(--accent-deep); }
</style>
