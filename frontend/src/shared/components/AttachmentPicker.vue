<script setup lang="ts">
import { ref } from 'vue'
import AppImage from './AppImage.vue'
import { uploadMedia } from '@/shared/api/mediaUpload'
import { mediaThumbnailUrl, photoAccept, photoHint, photoValidationError } from '@/shared/utils/media'

const props = withDefaults(defineProps<{ modelValue: string[]; limit?: number; disabled?: boolean; ratio?: string; illustration?: string | null; replaceable?: boolean; album?: boolean }>(), { limit: 50, ratio: '1 / 1' })
const emit = defineEmits<{ 'update:modelValue': [ids: string[]]; uploading: [active: boolean]; 'remove-illustration': [] }>()
const input = ref<HTMLInputElement>()
const busy = ref(false)
const error = ref('')

const replacing = ref<number | 'illustration'>()
function choosePhoto(target?: number | 'illustration') {
  replacing.value = target
  input.value?.click()
}

async function uploadAttachment(event: Event) {
  const element = event.target as HTMLInputElement
  const file = element.files?.[0]
  element.value = ''
  const target = replacing.value
  if (!file || busy.value || props.disabled) return
  if (typeof target !== 'number' && props.limit > 1 && props.modelValue.length >= props.limit) return
  error.value = photoValidationError(file)
  if (error.value) return
  busy.value = true
  emit('uploading', true)
  try {
    const media = await uploadMedia(file)
    const ids = [...props.modelValue]
    if (target === 'illustration') {
      ids.unshift(media.id)
      emit('remove-illustration')
    } else if (typeof target === 'number') {
      ids[target] = media.id
    } else if (props.limit === 1) {
      ids.splice(0, ids.length, media.id)
    } else {
      ids.push(media.id)
    }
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
  <div class="attachments" :class="{ strip: replaceable, album }">
    <div v-if="illustration || modelValue.length" class="attached-grid">
      <div v-if="illustration" class="attached-item">
        <AppImage :natural="album" :src="illustration" alt="示例插图" :ratio="ratio" />
        <button type="button" class="remove-photo" aria-label="移除示例插图"
          :disabled="disabled || busy" @click="emit('remove-illustration')">×</button>
        <button type="button" class="replace-photo" :disabled="disabled || busy || modelValue.length >= limit"
          @click="choosePhoto('illustration')">更换插图</button>
      </div>
      <div v-for="(id, index) in modelValue" :key="id" class="attached-item">
        <AppImage :natural="album" :src="mediaThumbnailUrl(id, album ? 'medium' : 'small')" :alt="'已关联照片 ' + (index + 1)" :ratio="ratio" />
        <button type="button" class="remove-photo" :aria-label="'移除照片 ' + (index + 1)"
          :disabled="disabled || busy" @click="removeAttachment(id)">×</button>
        <button v-if="replaceable" type="button" class="replace-photo" :aria-label="'更换照片 ' + (index + 1)"
          :disabled="disabled || busy" @click="choosePhoto(index)">更换照片</button>
      </div>
    </div>
    <input ref="input" type="file" :accept="photoAccept" hidden @change="uploadAttachment">
    <div class="add-photo">
      <button type="button" class="quiet-button" :disabled="disabled || busy || (limit > 1 && modelValue.length >= limit)"
      :title="album ? photoHint : undefined" @click="choosePhoto()">{{ busy ? '正在上传…' : limit === 1 && modelValue.length ? '更换封面' : '＋ 上传照片' }}</button>
      <p class="attachment-hint">{{ photoHint }}</p>
    </div>
    <p v-if="error" class="attachment-error" role="alert">{{ error }}</p>
  </div>
</template>

<style scoped>
.attachments { width: 100%; }
.attached-grid { display: grid; grid-template-columns: repeat(auto-fill, minmax(68px, 88px)); gap: 8px; margin-bottom: 10px; }
.attached-item { position: relative; }
.strip { display:flex; flex-wrap:wrap; align-items:center; gap:10px 18px; }
.strip .attached-grid { display:flex; flex-wrap:wrap; gap:10px; margin:0; }
.strip .attached-item { width:86px; }
.strip .add-photo { flex:1 1 140px; }
.strip .attachment-error { width:100%; }
.strip .attachment-hint { line-height:1.6; font-weight:400; }
.strip .remove-photo { color:var(--ink-2); }
.strip .remove-photo:hover { color:var(--danger); }
.strip .replace-photo { min-height:28px; }
@media (max-width:540px) { .strip .attached-item { width:76px; } }
.replace-photo { width:100%; min-height:32px; background:none; border:0; color:var(--accent-deep); font:var(--type-meta); }
.replace-photo:hover { text-decoration:underline; }
@media(pointer:coarse) {
  .replace-photo, .attached-item .remove-photo { min-height:44px; min-width:44px; }
}
.remove-photo { position: absolute; top: 3px; right: 3px; background: var(--surface); color: var(--danger); border: 1px solid var(--line-strong); border-radius: 50%; width: 28px; height: 28px; }
.attachment-hint, .attachment-error { font-size: 12px; margin: 5px 0; }
.attachment-hint { color: var(--muted); }
.attachment-error { color: var(--danger); }
.album .attached-grid { width:100%; display:grid; grid-template-columns:repeat(2,minmax(0,1fr)); align-items:start; gap:14px; }
.album .attached-item { width:100%; padding:5px; background:var(--surface); border:1px solid var(--line); }
.album .attached-item:first-child:nth-last-child(odd) { grid-column:1/-1; }
.album .remove-photo { top:10px; right:10px; }
.album .replace-photo {
  position:absolute; bottom:10px; right:10px; width:auto; max-width:calc(100% - 20px);
  padding:3px 10px; color:var(--ink); background:var(--surface); border-radius:16px;
}
.album :deep(.natural img) { border-radius:2px; }
.album .add-photo { display:flex; gap:12px; align-items:center; flex-wrap:wrap; }
.album .attachment-hint { flex:1 1 145px; }
</style>
