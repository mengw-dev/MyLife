<script setup lang="ts">
import { computed, ref } from 'vue'
import AttachmentPicker from '@/shared/components/AttachmentPicker.vue'
import AppImage from '@/shared/components/AppImage.vue'
import ResourceState from '@/shared/components/ResourceState.vue'
import { useResource } from '@/shared/composables/useResource'
import { mediaThumbnailUrl } from '@/shared/utils/media'
import { mediaApi } from '@/modules/media/api/media.api'

defineProps<{ disabled?: boolean }>()
const emit = defineEmits<{ uploading: [active: boolean] }>()
const cover = defineModel<string[]>({ required: true })
const open = ref(false)
const page = ref(1)
const { data, error, loading, retry } = useResource(async () =>
  open.value ? mediaApi.list(page.value, 12) : undefined)
const photos = computed(() => data.value?.records.filter(photo => !photo.templatePhoto) ?? [])

function chooseCover(id: string) {
  cover.value = [id]
  open.value = false
}
</script>

<template>
  <div class="cover-picker">
    <AttachmentPicker v-model="cover" :limit="1" ratio="4 / 3" :disabled="disabled" @uploading="emit('uploading', $event)" />
    <button type="button" class="quiet-button" :disabled="disabled" :aria-expanded="open" @click="open = !open">
      {{ open ? '收起相册' : '从相册选择封面' }}
    </button>
    <div v-if="open" class="photo-options">
      <ResourceState :loading="loading" :error="error" label="正在读取相册…" @retry="retry">
        <p v-if="!photos.length">这一页没有可选照片。</p>
        <ul v-else class="photo-grid">
          <li v-for="photo in photos" :key="photo.id">
            <button type="button" class="photo-option" :disabled="disabled"
              :aria-pressed="cover.includes(photo.id)" @click="chooseCover(photo.id)">
              <AppImage :src="mediaThumbnailUrl(photo.id)" alt="" />
              <span>{{ photo.description || photo.originalName }}</span>
            </button>
          </li>
        </ul>
        <div v-if="data && data.pages > 1" class="photo-pagination">
          <button type="button" class="quiet-button" :disabled="disabled || page <= 1" @click="page--">上一页</button>
          <span>第 {{ page }} 页 / 共 {{ data.pages }} 页</span>
          <button type="button" class="quiet-button" :disabled="disabled || page >= data.pages" @click="page++">下一页</button>
        </div>
      </ResourceState>
    </div>
  </div>
</template>

<style scoped>
.cover-picker { display: grid; justify-items: start; gap: 8px; }
.photo-options { width: 100%; min-width: 0; }
.photo-grid { display: grid; grid-template-columns: repeat(auto-fit, minmax(min(96px, 100%), 1fr)); gap: 8px; list-style: none; padding: 0; }
.photo-option { min-width: 0; width: 100%; display: grid; gap: 5px; padding: 5px; background: var(--surface); border: 1px solid var(--line); border-radius: var(--radius); color: var(--ink); }
.photo-option[aria-pressed=true] { border-color: var(--accent); }
.photo-option span { white-space: nowrap; overflow: hidden; text-overflow: ellipsis; }
.photo-pagination { display: flex; gap: 6px; flex-wrap: wrap; align-items: center; font: var(--type-meta); }
</style>
