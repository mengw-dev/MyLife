<script setup lang="ts">
import AppImage from '@/shared/components/AppImage.vue'
import type { YearHighlight } from '@/shared/types/entities'
import { mediaThumbnailUrl, mediaUrl } from '@/shared/utils/media'

defineProps<{ items: YearHighlight[] }>()
const labels = { diary: '日记', event: '事件', photo: '照片' }
</script>

<template>
  <ol class="year-highlights">
    <li v-for="item in items" :key="`${item.type}:${item.id}`">
      <a v-if="item.type === 'photo'" :href="mediaUrl(item.id)" target="_blank" rel="noopener noreferrer">
        <AppImage class="highlight-photo" :src="mediaThumbnailUrl(item.id)" :alt="item.title || '精选照片'" />
        {{ item.title || labels[item.type] }}
      </a>
      <RouterLink v-else-if="item.date" :to="{ name: 'timeline-day', params: { date: item.date },
        query: { source: 'review', back: $route.fullPath, focusType: item.type, focusId: item.id } }">
        {{ item.title || labels[item.type] }}
      </RouterLink>
      <span v-else>{{ item.title || labels[item.type] }}</span>
      <time v-if="item.date" :datetime="item.date">{{ item.date }}</time>
    </li>
  </ol>
</template>

<style scoped>
.year-highlights { display: grid; gap: 12px; padding-inline-start: 1.5rem; }
.year-highlights a { overflow-wrap: anywhere; }
.year-highlights time { margin-inline-start: .5rem; color: var(--muted); white-space: nowrap; }
.highlight-photo { display: block; width: 84px; aspect-ratio: 4/3; object-fit: cover; border-radius: 8px; }
</style>
