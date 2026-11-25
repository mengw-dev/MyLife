<script setup lang="ts">
/**
 * 相册页面：照片网格 + 详情弹窗 + 上传 + 删除（引用保护 409 由拦截器统一提示）。
 */
import { onBeforeUnmount, onMounted, ref } from 'vue'
import { ElButton, ElInput, ElMessage, ElMessageBox } from 'element-plus'
import { mediaApi } from '../api/media.api'
import type { MediaFile } from '@/shared/types/entities'
import { formatFileSize, photoAccept, photoHint, photoValidationError } from '@/shared/utils/media'
import AppLoading from '@/shared/components/AppLoading.vue'
import AppEmpty from '@/shared/components/AppEmpty.vue'
import { useLatestPage } from '@/shared/composables/useLatestPage'
import AppPagination from '@/shared/components/AppPagination.vue'
import AppDialog from '@/shared/components/AppDialog.vue'
import MediaCard from '../components/MediaCard.vue'

const { records, total, loading, failed: error, loadPage } = useLatestPage<MediaFile>()
const page = ref(1)
const pageSize = ref(12)

const uploadOpen = ref(false)
const uploadFile = ref<File | null>(null)
const uploadPreview = ref('')
const fileInput = ref<HTMLInputElement>()
const uploadError = ref('')
const uploadDescription = ref('')
const uploading = ref(false)

const detailOpen = ref(false)
const detail = ref<MediaFile | null>(null)
const detailImageFailed = ref(false)


function formatUploadDate(iso: string): string {
  return iso.slice(0, 16).replace('T', ' ')
}

function loadMediaPage() {
  return loadPage(() => mediaApi.list(page.value, pageSize.value))
}

function onPageChange(payload: { page: number; pageSize: number }) {
  page.value = payload.page
  pageSize.value = payload.pageSize
  loadMediaPage()
}

function openUpload() {
  uploadError.value = ''
  uploadDescription.value = ''
  uploadOpen.value = true
}

function releaseUploadPreviewUrl() {
  if (uploadPreview.value) {
    URL.revokeObjectURL(uploadPreview.value)
    uploadPreview.value = ''
  }
  uploadFile.value = null
}

function closeUpload() {
  if (uploading.value) return
  releaseUploadPreviewUrl()
  uploadOpen.value = false
}

function selectPhoto(event: Event) {
  const input = event.target as HTMLInputElement
  const file = input.files?.[0]
  input.value = ''
  if (!file) return
  releaseUploadPreviewUrl()
  uploadError.value = photoValidationError(file)
  if (uploadError.value) return
  uploadFile.value = file
  uploadPreview.value = URL.createObjectURL(file)
}

async function submitUpload() {
  if (!uploadFile.value || uploading.value) return
  uploadError.value = ''
  uploading.value = true
  try {
    await mediaApi.upload(uploadFile.value, uploadDescription.value || undefined)
    ElMessage.success('上传成功')
    releaseUploadPreviewUrl()
    uploadOpen.value = false
    page.value = 1
    loadMediaPage()
  } catch (cause) {
    uploadError.value = cause instanceof Error ? cause.message : '上传失败，请重试。'
  } finally {
    uploading.value = false
  }
}

function openDetail(media: MediaFile) {
  detailImageFailed.value = false
  detail.value = media
  detailOpen.value = true
}

function closeDetail() {
  detailOpen.value = false
  detail.value = null
}

async function confirmDelete(media: MediaFile) {
  try {
    await ElMessageBox.confirm(`确定删除「${media.originalName}」吗？删除后不可恢复。`, '删除照片', { type: 'warning' })
  } catch {
    return
  }
  try {
    await mediaApi.remove(media.id)
    ElMessage.success('已删除')
    if (detail.value?.id === media.id) closeDetail()
    if (records.value.length === 1 && page.value > 1) page.value -= 1
    loadMediaPage()
  } catch {
    // 删除失败（如照片仍被引用 409）由拦截器统一提示
  }
}

onMounted(loadMediaPage)
onBeforeUnmount(releaseUploadPreviewUrl)
</script>

<template>
  <div class="app-page album-page scroll-page">
    <header class="page-head">
      <div>
        <h1 class="page-title">相册</h1>
        <p class="page-sub">集中查看与整理你上传的照片</p>
      </div>
      <ElButton type="primary" @click="openUpload">上传照片</ElButton>
    </header>

    <AppLoading v-if="loading" text="正在加载照片…" />
    <div v-else-if="error" class="album-message">
      <AppEmpty text="照片加载失败，请稍后重试" />
      <ElButton @click="loadMediaPage">重新加载</ElButton>
    </div>
    <AppEmpty v-else-if="records.length === 0" text="还没有照片，点击右上角上传第一张吧" />
    <template v-else>
      <div class="media-grid-fallback scroll-content" tabindex="0" aria-label="相册照片">
        <MediaCard v-for="m in records" :key="m.id" :media="m" @select="openDetail" />
      </div>
      <AppPagination :page="page" :page-size="pageSize" :total="total" @change="onPageChange" />
    </template>

    <!-- 详情弹窗 -->
    <AppDialog :visible="detailOpen" title="照片详情" @close="closeDetail">
      <div v-if="detail" class="detail-body">
        <img v-if="!detailImageFailed" class="detail-img" :src="mediaApi.url(detail.id)" :alt="detail.description || detail.originalName" @error="detailImageFailed = true" />
        <div v-else class="detail-error">
          <p role="status">未能加载这张照片</p>
          <ElButton @click="detailImageFailed = false">重新加载</ElButton>
        </div>
        <dl class="detail-meta">
          <div class="detail-row"><dt>文件名</dt><dd>{{ detail.originalName }}</dd></div>
          <div class="detail-row"><dt>类型</dt><dd>{{ detail.mimeType }}</dd></div>
          <div class="detail-row"><dt>大小</dt><dd>{{ formatFileSize(detail.sizeBytes, 2) }}</dd></div>
          <div class="detail-row"><dt>上传时间</dt><dd>{{ formatUploadDate(detail.createdAt) }}</dd></div>
          <div class="detail-row"><dt>描述</dt><dd>{{ detail.description || '—' }}</dd></div>
        </dl>
      </div>
      <template #footer>
        <ElButton @click="closeDetail">关闭</ElButton>
        <ElButton v-if="detail" type="danger" plain @click="confirmDelete(detail)">删除</ElButton>
      </template>
    </AppDialog>

    <!-- 上传弹窗 -->
    <AppDialog :visible="uploadOpen" :busy="uploading" title="上传照片" @close="closeUpload">
      <div class="upload-body">
        <div>
          <input ref="fileInput" type="file" hidden :accept="photoAccept" @change="selectPhoto">
          <ElButton :disabled="uploading" @click="fileInput?.click()">{{ uploadFile ? '重新选择照片' : '选择照片' }}</ElButton>
          <p class="field-hint">{{ photoHint }}</p>
          <p v-if="uploadError" class="upload-error" role="alert">{{ uploadError }}</p>
        </div>
        <div v-if="uploadPreview" class="upload-preview">
          <img :src="uploadPreview" :alt="uploadFile?.name ?? ''" />
        </div>
        <label for="photo-description">照片描述（可选）</label>
        <ElInput id="photo-description" :disabled="uploading"
          v-model="uploadDescription"
          type="textarea"
          :rows="2"
          maxlength="200"
          show-word-limit
        />
      </div>
      <template #footer>
        <ElButton :disabled="uploading" @click="closeUpload">取消</ElButton>
        <ElButton type="primary" :disabled="!uploadFile" :loading="uploading" @click="submitUpload">上传</ElButton>
      </template>
    </AppDialog>
  </div>
</template>

<style scoped>
.album-page {
  max-width: 1080px;
}
.album-message {
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 12px;
}
.detail-body {
  display: flex;
  flex-direction: column;
  gap: 14px;
}
.detail-img {
  width: 100%;
  max-height: min(52dvh, 560px);
  object-fit: contain;
  border-radius: var(--radius);
  border: 1px solid var(--line);
  background: var(--bg-soft);
}
.detail-meta {
  margin: 0;
}
.detail-error { display:grid; justify-items:center; align-content:center; gap:10px; min-height:160px; background:var(--bg-soft); border-radius:var(--radius); color:var(--muted); }
.detail-row {
  display: flex;
  gap: 12px;
  padding: 6px 0;
  border-bottom: 1px dashed var(--line);
  font-size: 13px;
}
.detail-row:last-child {
  border-bottom: none;
}
.detail-row dt {
  flex: none;
  width: 72px;
  color: var(--muted);
}
.detail-row dd {
  margin: 0;
  color: var(--ink-2);
  word-break: break-all;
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
</style>
