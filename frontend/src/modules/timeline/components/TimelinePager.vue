<script setup lang="ts">
import type { Pagination } from '@/shared/types/http'
defineProps<{ page: Pagination; label: string }>()
defineEmits<{ change: [page: number] }>()
</script>

<template>
  <nav v-if="page.pages > 1 || page.page > 1" class="timeline-pager" :aria-label="label">
    <button class="quiet-button" type="button" :disabled="page.page <= 1"
      @click="$emit('change', Math.min(page.page - 1, Math.max(1, page.pages)))">‹ 上一页</button>
    <span>{{ page.page }} / {{ Math.max(1, page.pages) }} 页</span>
    <button class="quiet-button" type="button" :disabled="page.page >= page.pages"
      @click="$emit('change', page.page + 1)">下一页 ›</button>
  </nav>
</template>

<style scoped>
.timeline-pager { display: flex; flex-wrap: wrap; gap: 10px; align-items: center; justify-content: flex-end; margin-top: 12px; color: var(--muted); font-size: 13px; }
</style>
