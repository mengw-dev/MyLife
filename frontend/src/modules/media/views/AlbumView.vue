<script setup lang="ts">
import DateField from '@/shared/components/DateField.vue'
import { Upload } from '@element-plus/icons-vue'
import { computed, onBeforeUnmount, onMounted, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElButton, ElInput, ElMessage } from 'element-plus'
import { mediaApi } from '../api/media.api'
import type { MediaFile } from '@/shared/types/entities'
import { photoAccept, photoHint, photoValidationError } from '@/shared/utils/media'
import AppLoading from '@/shared/components/AppLoading.vue'
import CollectionEmpty from '@/shared/components/CollectionEmpty.vue'
import { useLatestPage } from '@/shared/composables/useLatestPage'
import AppPagination from '@/shared/components/AppPagination.vue'
import AppDialog from '@/shared/components/AppDialog.vue'
import AlbumPhotoDetail from '../components/AlbumPhotoDetail.vue'
import MediaCard from '../components/MediaCard.vue'
import { validDateKey } from '@/shared/utils/date'
import { ApiError } from '@/shared/api/http'
import { readPageNumber } from '@/shared/utils/pagination'
import { useUnsavedGuard } from '@/shared/composables/useUnsavedGuard'

const route = useRoute()
const router = useRouter()
const { records, total, loading, failed: error, loadPage } = useLatestPage<MediaFile>()
const sizes = [10, 12, 20, 50, 100]
const initialSize = readPageNumber(route.query.pageSize, 12, 100)
const page = ref(readPageNumber(route.query.page))
const pageSize = ref(sizes.includes(initialSize) ? initialSize : 12)
const keyword = ref(typeof route.query.q === 'string' ? route.query.q.trim().slice(0, 100) : '')
const appliedKeyword = ref(keyword.value)

function syncAlbumQuery() {
  if (route.name !== 'manage-albums') return
  void router.replace({ name: 'manage-albums', query: {
    ...route.query, q: appliedKeyword.value || undefined,
    page: page.value > 1 ? page.value : undefined,
    pageSize: pageSize.value !== 12 ? pageSize.value : undefined,
  } })
}
const firstPhoto = computed(() => !loading.value && !error.value && total.value === 0 && !appliedKeyword.value)

const uploadOpen = ref(false)
const uploadFile = ref<File | null>(null)
const uploadPreviewUrl = ref('')
const fileInput = ref<HTMLInputElement>()
const uploadError = ref('')
const uploadDescription = ref('')
const uploadTakenDate = ref('')
const uploading = ref(false)
const uploadUncertain = ref(false)
const confirmDiscard = useUnsavedGuard(() => uploadOpen.value && !uploadUncertain.value
  && !!(uploadFile.value || uploadDescription.value || uploadTakenDate.value || uploading.value))
let active = true

const detail = ref<MediaFile | null>(null)

async function loadMediaPage() {
  const requested = page.value
  await loadPage(() => mediaApi.list(requested, pageSize.value, appliedKeyword.value || undefined))
  if (loading.value || error.value || page.value !== requested) return
  const lastPage = Math.max(1, Math.ceil(total.value / pageSize.value))
  if (requested > lastPage) {
    page.value = lastPage
    syncAlbumQuery()
    if (total.value > 0) await loadMediaPage()
  }
}

function searchAlbum() {
  appliedKeyword.value = keyword.value.trim()
  page.value = 1
  syncAlbumQuery()
  void loadMediaPage()
}

function closePhoto() {
  detail.value = null
  if (route.name === 'manage-albums' && route.query.photo !== undefined) {
    void router.replace({ name: 'manage-albums', query: { ...route.query, photo: undefined } })
  }
}

watch(() => route.query.photo, async (id, _previous, onCleanup) => {
  detail.value = null
  if (route.name !== 'manage-albums' || id === undefined) return
  if (typeof id !== 'string' || !/^[1-9]\d{0,18}$/.test(id)) {
    closePhoto()
    return
  }
  let current = true
  onCleanup(() => { current = false })
  try {
    const photo = await mediaApi.detail(id)
    if (current && !detail.value) detail.value = photo
  } catch {
    if (current && !detail.value) closePhoto()
  }
}, { immediate: true })

function onPageChange(payload: { page: number; pageSize: number }) {
  page.value = payload.page
  pageSize.value = payload.pageSize
  syncAlbumQuery()
  loadMediaPage()
}

function openUpload() {
  uploadUncertain.value = false
  uploadError.value = ''
  uploadDescription.value = ''
  uploadTakenDate.value = ''
  uploadOpen.value = true
}

function clearSelectedUpload() {
  if (uploadPreviewUrl.value) {
    URL.revokeObjectURL(uploadPreviewUrl.value)
    uploadPreviewUrl.value = ''
  }
  uploadFile.value = null
}

function showUploadedPhotos() {
  keyword.value = ''
  searchAlbum()
}

async function closeUpload() {
  if (uploading.value || !await confirmDiscard()) return
  clearSelectedUpload()
  uploadOpen.value = false
  if (uploadUncertain.value) showUploadedPhotos()
}

function selectPhoto(event: Event) {
  const input = event.target as HTMLInputElement
  const file = input.files?.[0]
  input.value = ''
  if (!file) return
  clearSelectedUpload()
  uploadError.value = photoValidationError(file)
  if (uploadError.value) return
  uploadFile.value = file
  uploadPreviewUrl.value = URL.createObjectURL(file)
}

async function submitUpload() {
  if (!uploadFile.value || uploading.value || uploadUncertain.value) return
  uploadError.value = ''
  if (uploadTakenDate.value && !validDateKey(uploadTakenDate.value)) {
    uploadError.value = '请填写有效的拍摄日期。'
    return
  }
  uploading.value = true
  try {
    await mediaApi.upload(uploadFile.value, uploadDescription.value || undefined, uploadTakenDate.value || undefined)
    if (!active) return
    ElMessage.success('上传成功')
    clearSelectedUpload()
    uploadOpen.value = false
    showUploadedPhotos()
  } catch (cause) {
    uploadUncertain.value = cause instanceof ApiError && cause.writeUncertain
    uploadError.value = uploadUncertain.value ? '上传结果待确认，请先核对相册。'
      : cause instanceof Error ? cause.message : '上传失败，请重试。'
  } finally {
    uploading.value = false
  }
}

function updatePhoto(media: MediaFile) {
  if (detail.value?.id === media.id) detail.value = media
  void loadMediaPage()
}

function onPhotoRemoved() {
  closePhoto()
  void loadMediaPage()
}

onMounted(loadMediaPage)
onBeforeUnmount(() => {
  active = false
  clearSelectedUpload()
})
</script>

<template>
  <div class="app-page album-page scroll-page">
    <header class="page-head">
      <div>
        <h1 class="page-title">相册</h1>
      </div>
      <form v-if="!firstPhoto" class="album-search" @submit.prevent="searchAlbum">
        <ElInput v-model="keyword" clearable maxlength="100" placeholder="按文件名或描述找照片" aria-label="搜索照片" @clear="searchAlbum" />
        <ElButton native-type="submit">搜索</ElButton>
      </form>
      <ElButton v-if="!firstPhoto" type="primary" @click="openUpload">上传照片</ElButton>
    </header>

    <AppLoading v-if="loading && !records.length" text="正在加载照片…" />
    <div v-else-if="error" class="album-message">
      <p role="alert">暂时无法读取照片</p>
      <ElButton @click="loadMediaPage">重新加载</ElButton>
    </div>
    <CollectionEmpty v-else-if="firstPhoto" title="放入第一张照片" illustration="photo"
      description="从一张想留在年鉴里的照片开始。" action="上传照片" @action="openUpload" />
    <CollectionEmpty v-else-if="records.length === 0" filtered :title="'没有找到「' + appliedKeyword + '」相关的照片'"
      description="试试文件名或照片描述中的其他词。" action="查看全部照片" @action="keyword = ''; searchAlbum()" />
    <template v-else>
      <div :inert="loading" :aria-busy="loading" class="album-grid scroll-content" tabindex="0" aria-label="相册照片">
        <MediaCard v-for="m in records" :key="m.id" :media="m" @select="detail = $event" />
      </div>
      <AppPagination :inert="loading" :page="page" :page-size="pageSize" :page-sizes="sizes" :total="total" @change="onPageChange" />
    </template>

    <AlbumPhotoDetail
      :media="detail"
      @close="closePhoto"
      @updated="updatePhoto"
      @removed="onPhotoRemoved"
    />

    <!-- 上传弹窗 -->
    <AppDialog :icon="Upload" :visible="uploadOpen" :busy="uploading" title="上传照片" :before-close="closeUpload">
      <div class="upload-body">
        <div class="file-choice">
          <input ref="fileInput" type="file" hidden :accept="photoAccept" @change="selectPhoto">
          <ElButton :disabled="uploading || uploadUncertain" @click="fileInput?.click()">{{ uploadFile ? '重新选择照片' : '选择照片' }}</ElButton>
          <p class="field-hint">{{ photoHint }}</p>
          <p v-if="uploadError" class="upload-error" role="alert">{{ uploadError }}</p>
        </div>
        <div v-if="uploadPreviewUrl" class="upload-preview">
          <img :src="uploadPreviewUrl" :alt="uploadFile?.name ?? ''" />
        </div>
        <label for="photo-description">照片描述（可选）</label>
        <ElInput id="photo-description" :disabled="uploading || uploadUncertain"
          v-model="uploadDescription"
          type="textarea"
          :rows="2"
          maxlength="500"
          show-word-limit
        />
        <label for="photo-taken-date">拍摄日期（可选）</label>
        <DateField id="photo-taken-date" v-model="uploadTakenDate" label="拍摄日期" :disabled="uploading || uploadUncertain" />
      </div>
      <template #footer>
        <ElButton :disabled="uploading" @click="closeUpload">{{ uploadUncertain ? '返回相册核对' : '取消' }}</ElButton>
        <ElButton type="primary" :disabled="!uploadFile || uploadUncertain" :loading="uploading" @click="submitUpload">上传</ElButton>
      </template>
    </AppDialog>
  </div>
</template>

<style scoped>
.album-page {
  max-width: 1080px;
}
.album-search {
  display: flex;
  gap: 8px;
  flex: 1 1 220px;
  min-width: 0;
  max-width: 420px;
}
.album-search .el-input { flex: 1; min-width: 0; }
.album-message {
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 12px;
}
.upload-body {
  display: flex;
  flex-direction: column;
  gap: 14px;
}
.upload-preview img {
  width: 100%;
  max-height: 260px;
  object-fit: contain;
  border-radius: var(--radius);
  border: 1px solid var(--line);
  background: var(--bg-soft);
}
.upload-body label { margin-bottom:-8px; color:var(--ink-2); font:var(--type-meta); }
.upload-error { margin-top:6px; color:var(--danger); font:var(--type-meta); overflow-wrap:anywhere; }
.album-grid {
  display: grid;
  grid-template-columns: repeat(4, minmax(0, 1fr));
  align-content: start;
  gap: 14px 20px;
}
@media (max-width: 940px) { .album-grid { grid-template-columns: repeat(3, minmax(0, 1fr)); } }
@media (max-width: 640px) { .album-grid { grid-template-columns: repeat(2, minmax(0, 1fr)); gap: 8px 12px; } }
@media (max-width: 640px) {
  .album-search { order: 1; flex: 0 0 100%; max-width: none; }
}
</style>
