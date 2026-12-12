<script setup lang="ts">
import AppImage from '@/shared/components/AppImage.vue'
import { mediaThumbnailUrl } from '@/shared/utils/media'
import type { MediaFile } from '@/shared/types/entities'

const props = defineProps<{ media: MediaFile }>()

const emit = defineEmits<{
  (e: 'select', media: MediaFile): void
}>()

</script>

<template>
  <button type="button" class="media-card" @click="emit('select', props.media)">
    <AppImage :src="mediaThumbnailUrl(props.media.id)" :alt="props.media.description || props.media.originalName" />
    <div class="media-meta">
      <span class="media-name">{{ props.media.description || props.media.originalName }}</span>
      <span v-if="props.media.takenDate || props.media.templatePhoto" class="media-date">
        {{ props.media.takenDate }} {{ props.media.templatePhoto ? '模板配图' : '' }}
      </span>
    </div>
  </button>
</template>

<style scoped>
.media-card {
  min-width: 0;
  padding: 0;
  border: 0;
  background: transparent;
  align-self: start;
  text-align: left;
  cursor: pointer;
  border-radius: var(--radius);
}
.media-meta { display: grid; padding: 10px 2px; gap: 4px; }
.media-name {
  font: 600 15px/1.6 var(--font-serif);
  color: var(--ink);
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}
.media-date { font-size: 12px; color: var(--muted); word-spacing: 6px; }
.media-card:hover .media-name { color: var(--accent-deep); }
</style>
