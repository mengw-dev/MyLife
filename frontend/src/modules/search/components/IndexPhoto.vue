<script setup lang="ts">
import { yearbookApi, type Bookmark } from '@/modules/yearbook/api/yearbook.api'
import AppDialog from '@/shared/components/AppDialog.vue'
import { mediaUrl } from '@/shared/utils/media'
import { useResource } from '@/shared/composables/useResource'
import type { SearchItem } from '../api/search.api'

const props = defineProps<{ item: SearchItem; pageOf: (date: string) => number }>()
defineEmits<{ close: []; read: [entry: Bookmark]; album: [] }>()
const { data, loading, error, retry } = useResource(() =>
  yearbookApi.photoEntries(props.item.id))
</script>

<template>
  <AppDialog visible title="照片" width="720px" @close="$emit('close')">
    <img :src="mediaUrl(item.id)" :alt="item.title || '照片'">
    <p>{{ item.date }}　{{ item.snippet || item.title }}</p>
    <div class="links">
      <span v-if="loading" role="status">正在查找关联书页…</span>
      <button v-else-if="error" type="button" class="quiet-button" @click="retry">重新查找关联书页</button>
      <button v-for="entry in data" :key="entry.type + entry.id" type="button" class="quiet-button" @click="$emit('read', entry)">
        {{ entry.date }} · {{ entry.title || (entry.type === 'diary' ? '日记' : '事件') }}
        {{ pageOf(entry.date) ? '第 ' + pageOf(entry.date) + ' 页' : '阅读' }} ↗
      </button>
      <button type="button" class="quiet-button" @click="$emit('album')">在相册中查看</button>
    </div>
  </AppDialog>
</template>

<style scoped>
img { display:block; width:100%; max-height:55dvh; object-fit:contain; border-radius:12px; }
p { color:var(--ink-2); overflow-wrap:anywhere; line-height:1.8; }
.links button { white-space:normal; overflow-wrap:anywhere; }
.links { display:flex; flex-wrap:wrap; gap:8px; align-items:center; }
</style>
