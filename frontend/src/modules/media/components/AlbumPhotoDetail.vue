<script setup lang="ts">
import { computed, ref, watch } from 'vue'
import { ElButton, ElInput, ElMessage, ElMessageBox } from 'element-plus'
import AppDialog from '@/shared/components/AppDialog.vue'
import type { MediaFile } from '@/shared/types/entities'
import { formatFileSize } from '@/shared/utils/media'
import { useAuthStore } from '@/stores/auth'
import { mediaApi } from '../api/media.api'

const props = defineProps<{ media: MediaFile | null }>()
const emit = defineEmits<{
  close: []
  updated: [media: MediaFile]
  removed: []
}>()

const auth = useAuthStore()
const editing = ref(false)
const description = ref('')
const error = ref('')
const busy = ref(false)
const imageFailed = ref(false)
const borrowed = computed(() => Boolean(props.media?.templatePhoto && auth.user?.trial))

watch(() => props.media?.id, () => {
  editing.value = false
  error.value = ''
  imageFailed.value = false
})

function beginEdit() {
  description.value = props.media?.description ?? ''
  error.value = ''
  editing.value = true
}

async function saveDescription() {
  if (!props.media || busy.value) return
  busy.value = true
  error.value = ''
  try {
    emit('updated', await mediaApi.updateDescription(props.media.id, {
      description: description.value.trim() || null,
    }))
    editing.value = false
    ElMessage.success('描述已保存')
  } catch (cause) {
    error.value = cause instanceof Error ? cause.message : '保存描述失败，请重试。'
  } finally {
    busy.value = false
  }
}

async function confirmRemoval() {
  const media = props.media
  if (!media || busy.value) return
  const hide = borrowed.value
  const title = hide ? '隐藏模板配图' : '删除照片'
  const message = hide
    ? `从本次相册隐藏「${media.originalName}」吗？重新进入体验后会恢复显示。`
    : `确定删除「${media.originalName}」吗？删除后不可恢复。`
  busy.value = true
  try {
    await ElMessageBox.confirm(message, title, {
      type: 'warning',
      confirmButtonText: hide ? '隐藏' : '删除',
    })
    await mediaApi.remove(media.id)
    ElMessage.success(hide ? '已从本次相册隐藏' : '已删除')
    emit('removed')
  } catch {
    // 取消无需处理。请求错误由 API 拦截器提示。
  } finally {
    busy.value = false
  }
}
</script>

<template>
  <AppDialog :visible="!!media" :busy="busy" title="照片详情" @close="emit('close')">
    <div v-if="media" class="detail-body">
      <img
        v-if="!imageFailed"
        class="detail-img"
        :src="mediaApi.url(media.id)"
        :alt="media.description || media.originalName"
        @error="imageFailed = true"
      />
      <div v-else class="detail-error">
        <p role="status">未能加载这张照片</p>
        <ElButton @click="imageFailed = false">重新加载</ElButton>
      </div>
      <dl class="detail-meta">
        <div class="detail-row"><dt>文件名</dt><dd>{{ media.originalName }}</dd></div>
        <div class="detail-row"><dt>类型</dt><dd>{{ media.mimeType }}</dd></div>
        <div class="detail-row"><dt>大小</dt><dd>{{ formatFileSize(media.sizeBytes, 2) }}</dd></div>
        <div class="detail-row">
          <dt>{{ media.templatePhoto ? '收录时间' : '上传时间' }}</dt>
          <dd>{{ media.createdAt.slice(0, 16).replace('T', ' ') }}</dd>
        </div>
        <div v-if="!editing" class="detail-row"><dt>描述</dt><dd>{{ media.description || '—' }}</dd></div>
      </dl>
      <div v-if="editing" class="description-editor">
        <label for="album-photo-description">照片描述</label>
        <ElInput
          id="album-photo-description"
          v-model="description"
          type="textarea"
          :rows="3"
          :disabled="busy"
          maxlength="500"
          show-word-limit
        />
        <p v-if="borrowed" class="field-hint">描述修改只在本次体验的相册里生效。</p>
        <p v-if="error" class="description-error" role="alert">{{ error }}</p>
      </div>
    </div>
    <template #footer>
      <template v-if="media && editing">
        <ElButton :disabled="busy" @click="editing = false">取消修改</ElButton>
        <ElButton type="primary" :loading="busy" @click="saveDescription">保存描述</ElButton>
      </template>
      <template v-else-if="media">
        <ElButton :disabled="busy" @click="emit('close')">关闭</ElButton>
        <ElButton
          v-if="borrowed || !media.templatePhoto"
          :disabled="busy"
          :type="borrowed ? undefined : 'danger'"
          plain
          @click="confirmRemoval"
        >
          {{ borrowed ? '在本次相册隐藏' : '删除' }}
        </ElButton>
        <ElButton :disabled="busy" type="primary" @click="beginEdit">修改描述</ElButton>
      </template>
    </template>
  </AppDialog>
</template>

<style scoped>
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
.detail-error {
  display: grid;
  place-content: center;
  justify-items: center;
  gap: 10px;
  min-height: 160px;
  border-radius: var(--radius);
  background: var(--bg-soft);
  color: var(--muted);
}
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
  overflow-wrap: anywhere;
}
.description-editor {
  display: grid;
  gap: 6px;
}
.description-error {
  color: var(--danger);
  overflow-wrap: anywhere;
}
</style>
