<script setup lang="ts">
/**
 * 相册网格卡片：缩略图 + 文件名 + 大小，点击回传当前照片。
 */
import AppImage from '@/shared/components/AppImage.vue'
import { formatFileSize, mediaThumbnailUrl } from '@/shared/utils/media'
import type { MediaFile } from '@/shared/types/entities'

const props = defineProps<{ media: MediaFile }>()

const emit = defineEmits<{
  (e: 'select', media: MediaFile): void
}>()

</script>

<template>
  <button type="button" class="media-card" @click="emit('select', props.media)">
    <AppImage :src="mediaThumbnailUrl(props.media.id)" :alt="props.media.originalName" />
    <div class="media-meta">
      <span class="media-name">{{ props.media.originalName }}</span>
      <span v-if="props.media.description" class="media-desc">{{ props.media.description }}</span>
      <span class="media-size">
        <template v-if="props.media.takenDate">{{ props.media.takenDate }} · </template>
        {{ props.media.templatePhoto ? '模板配图 · ' : '' }}{{ formatFileSize(props.media.sizeBytes) }}
      </span>
    </div>
  </button>
</template>

<style scoped>
.media-card {
  min-width:0;
  background: var(--surface);
  border: 1px solid var(--line);
  border-radius: var(--radius-card);
  box-shadow: var(--shadow-card);
  padding: 8px;
  text-align: left;
  cursor: pointer;
  transition: border-color var(--dur) ease, box-shadow var(--dur) ease;
}
.media-card:hover {
  border-color: var(--accent);
  box-shadow: var(--shadow-panel);
}
.media-meta {
  display: flex;
  flex-direction: column;
  gap: 2px;
  padding: 8px 4px 2px;
}
.media-name {
  font-size: 13px;
  color: var(--ink-2);
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}
.media-desc {
  font-size: 12px;
  color: var(--ink-2);
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}
.media-size {
  font-size: 12px;
  color: var(--muted);
}
</style>
