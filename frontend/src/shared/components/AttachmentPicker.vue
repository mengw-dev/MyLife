<script setup lang="ts">
import { ref } from 'vue'
import AppImage from './AppImage.vue'
import { uploadMedia } from '@/shared/api/mediaUpload'
import { mediaThumbnailUrl, photoAccept, photoHint, photoValidationError } from '@/shared/utils/media'

const props = withDefaults(defineProps<{ modelValue: string[]; limit?: number; disabled?: boolean; ratio?: string }>(), { limit: 50, ratio: '1 / 1' })
const emit = defineEmits<{ 'update:modelValue': [ids: string[]]; uploading: [active: boolean] }>()
const input = ref<HTMLInputElement>()
const busy = ref(false)
const error = ref('')

async function uploadAttachment(event: Event) {
  const element = event.target as HTMLInputElement
  const file = element.files?.[0]
  element.value = ''
  if (!file || busy.value || props.disabled || (props.limit > 1 && props.modelValue.length >= props.limit)) return
  error.value = photoValidationError(file)
  if (error.value) return
  busy.value = true
  emit('uploading', true)
  try {
    const media = await uploadMedia(file)
    const ids = props.limit === 1 ? [media.id] : [...props.modelValue, media.id]
    emit('update:modelValue', ids)
  } catch (cause) {
    error.value = cause instanceof Error ? cause.message : '上传失败，请重试'
  } finally {
    busy.value = false
    emit('uploading', false)
  }
}

function removeAttachment(id: string) {
  emit('update:modelValue', props.modelValue.filter(item => item !== id))
}
</script>

<template>
  <div class="attachments">
    <div v-if="modelValue.length" class="attached-grid">
      <div v-for="(id, index) in modelValue" :key="id" class="attached-item">
        <AppImage :src="mediaThumbnailUrl(id)" :alt="'已关联照片 ' + (index + 1)" :ratio="ratio" />
        <button type="button" class="remove-photo" :aria-label="'移除照片 ' + (index + 1)"
          :disabled="disabled || busy" @click="removeAttachment(id)">×</button>
      </div>
    </div>
    <input ref="input" type="file" :accept="photoAccept" hidden @change="uploadAttachment">
    <button type="button" class="quiet-button" :disabled="disabled || busy || (limit > 1 && modelValue.length >= limit)"
      @click="input?.click()">{{ busy ? '正在上传…' : limit === 1 && modelValue.length ? '更换封面' : '＋ 上传照片' }}</button>
    <p v-if="error" class="attachment-error" role="alert">{{ error }}</p>
    <p class="attachment-hint">{{ photoHint }}</p>
  </div>
</template>

<style scoped>
.attachments { width: 100%; }
.attached-grid { display: grid; grid-template-columns: repeat(auto-fill, minmax(68px, 88px)); gap: 8px; margin-bottom: 10px; }
.attached-item { position: relative; }
.remove-photo { position: absolute; top: 3px; right: 3px; background: var(--surface); color: var(--danger); border: 1px solid var(--line-strong); border-radius: 50%; width: 28px; height: 28px; }
.attachment-hint, .attachment-error { font-size: 12px; margin: 5px 0; }
.attachment-hint { color: var(--muted); }
.attachment-error { color: var(--danger); }
</style>
