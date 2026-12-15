<script setup lang="ts">
import { Picture } from '@element-plus/icons-vue'
import { computed, ref } from 'vue'
import AppDialog from '@/shared/components/AppDialog.vue'
import AttachmentPicker from '@/shared/components/AttachmentPicker.vue'
import AppImage from '@/shared/components/AppImage.vue'
import ResourceState from '@/shared/components/ResourceState.vue'
import { useResource } from '@/shared/composables/useResource'
import { mediaThumbnailUrl } from '@/shared/utils/media'
import { mediaApi } from '@/modules/media/api/media.api'

defineProps<{ label: string; disabled?: boolean }>()
const expanded = ref(false)
const emit = defineEmits<{ uploading: [active: boolean] }>()
const cover = defineModel<string[]>({ required: true })
const open = ref(false)
const page = ref(1)
const { data, error, loading, retry } = useResource(async () =>
  open.value ? mediaApi.list(page.value, 12, undefined, true) : undefined)
const photos = computed(() => data.value?.records.filter(photo => !photo.templatePhoto) ?? [])

const candidate = ref('')
function browseAlbum() {
  page.value = 1
  candidate.value = cover.value[0] ?? ''
  open.value = true
}

function confirmCover() {
  if (!candidate.value || !photos.value.some(photo => photo.id === candidate.value)) return
  cover.value = [candidate.value]
  open.value = false
}
</script>

<template>
  <section class="review-cover-field">
    <div class="cover-heading">
      <h2>{{ label }}（可选）</h2>
      <button v-if="!cover.length" type="button" class="quiet-button" :disabled="disabled" :aria-expanded="expanded" @click="expanded = !expanded">
        {{ expanded ? '收起' : '＋ 添加封面' }}
      </button>
    </div>
    <div v-show="expanded || cover.length" class="cover-picker">
    <AttachmentPicker v-model="cover" :limit="1" ratio="3 / 2" :disabled="disabled" @uploading="emit('uploading', $event)" />
    <button type="button" class="quiet-button" :disabled="disabled" aria-haspopup="dialog" @click="browseAlbum">
      从相册选择封面
    </button>
    <AppDialog :icon="Picture" :visible="open" title="选择封面" width="720px" @close="open = false">
      <ResourceState :loading="loading" :error="error" label="正在读取相册…" @retry="retry">
        <p v-if="!photos.length">相册中还没有自己上传的照片。</p>
        <ul v-else class="photo-grid">
          <li v-for="photo in photos" :key="photo.id">
            <button type="button" class="photo-option" :disabled="disabled"
              :aria-pressed="candidate === photo.id" @click="candidate = photo.id">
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
      <template #footer>
        <button type="button" class="quiet-button" @click="open = false">取消</button>
        <button type="button" class="primary-link"
          :disabled="disabled || loading || !!error || !photos.some(photo => photo.id === candidate)"
          @click="confirmCover">设为封面</button>
      </template>
    </AppDialog>
    </div>
  </section>
</template>

<style scoped>
.photo-grid { display: grid; grid-template-columns: repeat(auto-fit, minmax(min(158px, 100%), 1fr)); gap: 12px; list-style: none; padding: 0; }
.photo-grid li { min-width: 0; }
@media (max-width: 480px) {
  .photo-grid { grid-template-columns: repeat(2, minmax(0, 1fr)); }
}
.review-cover-field { padding-block:10px; border-top:1px solid var(--line); }
.cover-heading { display:flex; align-items:center; justify-content:space-between; flex-wrap:wrap; gap:8px; }
.cover-heading h2 { font:500 15px/1.5 var(--font-sans); }
.photo-option { min-width: 0; width: 100%; display: grid; gap: 8px; padding: 8px; background: var(--surface); border: 1px solid var(--line); border-radius: var(--radius); color: var(--ink); }
.photo-option[aria-pressed=true] { border-color: var(--accent); }
.photo-option span { white-space: nowrap; overflow: hidden; text-overflow: ellipsis; }
.photo-pagination { margin-top: 18px; display: flex; gap: 6px; flex-wrap: wrap; align-items: center; font: var(--type-meta); }
.cover-picker {
  display:flex;
  align-items:center;
  gap:10px 16px;
  padding-top:12px;
  flex-wrap:wrap;
}
.cover-picker :deep(.attachments) { display:contents; }
.cover-picker :deep(.attached-grid) {
  flex:0 0 min(260px,100%);
  grid-template-columns:minmax(0, 1fr);
  margin:0;
}
.cover-picker :deep(.remove-photo) { top:8px; right:8px; width:34px; height:34px; }
.cover-picker :deep(.attachment-hint), .cover-picker :deep(.attachment-error) {
  order:1;
  margin:0;
  font:var(--type-meta);
  color:var(--muted);
}
.cover-picker :deep(.attachment-error) { flex-basis:100%; color:var(--danger); }
</style>
