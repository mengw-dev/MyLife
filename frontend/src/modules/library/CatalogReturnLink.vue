<script setup lang="ts">
import { computed } from 'vue'
import { useRoute, useRouter } from 'vue-router'

const route = useRoute()
const router = useRouter()
const destination = computed(() => {
  const from = route.query.fromCatalog
  if (typeof from === 'string' && from.startsWith('/manage/library')) {
    const target = router.resolve(from)
    if (['library', 'library-new', 'library-edit'].includes(String(target.name))) return target.fullPath
  }
  return '/manage/library'
})
</script>
<template>
  <RouterLink class="catalog-back" :to="destination" :aria-label="destination.split('?')[0] === '/manage/library' ? '返回记录目录' : '返回编辑页'">
    <span aria-hidden="true">←</span> {{ destination.split('?')[0] === '/manage/library' ? '返回目录' : '返回编辑页' }}
  </RouterLink>
</template>
<style scoped>
.catalog-back { display:inline-flex; align-items:center; gap:5px; min-height:36px; padding:6px 10px; border:1px solid var(--line); border-radius:8px; color:var(--accent-deep); background:var(--accent-soft); font:600 13px/1.4 var(--font-sans); white-space:nowrap; }
.catalog-back:is(:hover,:focus-visible) { border-color:var(--accent); }
</style>
