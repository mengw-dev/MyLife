<script setup lang="ts">
import { reactive, ref, watch } from 'vue'
import AttachmentPicker from '@/shared/components/AttachmentPicker.vue'
import { usePreviewStore } from '@/stores/preview'
import { validDateKey } from '@/shared/utils/date'
import type { DiaryFormValue, DiaryPayload } from '../api/diary.api'

const props = defineProps<{
  mode: 'create' | 'edit'
  initial: DiaryFormValue
  submitting?: boolean
  locked?: boolean
}>()
const emit = defineEmits<{ submit: [payload: DiaryPayload]; cancel: [] }>()
const preview = usePreviewStore()
const form = reactive({ ...props.initial, tagNames: [...props.initial.tagNames], mediaIds: [...props.initial.mediaIds] })
const uploading = ref(false)
const validation = ref('')

watch(() => [form.title, form.content, form.recordDate, form.mediaIds.join(',')], () => {
  if (props.locked || props.submitting) return
  const changed = form.title !== props.initial.title || form.content !== props.initial.content
    || form.recordDate !== props.initial.recordDate || form.mediaIds.join(',') !== props.initial.mediaIds.join(',')
  preview.setDraft(changed ? {
    kind: 'diary', mode: props.mode, id: form.id, date: form.recordDate,
    originDate: props.mode === 'edit' ? props.initial.recordDate : undefined,
    title: form.title, content: form.content, mediaIds: [...form.mediaIds],
  } : null)
}, { immediate: true })

function submit() {
  if (props.locked || props.submitting || uploading.value) return
  validation.value = ''
  if (!form.title.trim() || !form.content.trim() || !validDateKey(form.recordDate)) {
    validation.value = '请填写标题、正文和有效的记录日期。'
    return
  }
  emit('submit', {
    title: form.title.trim(), content: form.content, recordDate: form.recordDate,
    stageId: form.stageId || null, tagNames: [...form.tagNames], mediaIds: [...form.mediaIds],
  })
}
</script>

<template>
  <form class="diary-form" @submit.prevent="submit">
    <fieldset :disabled="submitting || locked">
      <div class="diary-heading">
        <label>标题<input v-model="form.title" required maxlength="200" placeholder="这一天发生了什么？"></label>
        <label>记录日期<input v-model="form.recordDate" type="date" min="1000-01-01" max="9999-12-31" required></label>
      </div>
      <label class="writing-field">正文<textarea v-model="form.content" required maxlength="100000" rows="9" placeholder="写下一件你愿意在以后想起的事。"></textarea></label>
      <div class="photo-field">
        <span class="field-label">照片</span>
        <AttachmentPicker v-model="form.mediaIds" :disabled="submitting || locked" @uploading="uploading = $event" />
      </div>
      <p v-if="form.stageId || form.tagNames.length" class="kept-note">原有阶段和标签会随记录保留。</p>
    </fieldset>
    <p v-if="validation" class="validation" role="alert">{{ validation }}</p>
    <div class="form-actions">
      <button type="button" class="quiet-button" :disabled="submitting || uploading" @click="emit('cancel')">返回日记列表</button>
      <button type="submit" class="primary-link" :disabled="submitting || locked || uploading">{{ submitting ? '正在保存…' : '保存日记' }}</button>
    </div>
  </form>
</template>

<style scoped>
.diary-form { padding: clamp(16px, 3vw, 26px); border: 1px solid var(--line); border-radius: var(--radius-card); background: var(--surface); }
fieldset { border: 0; padding: 0; margin: 0; min-inline-size: 0; }
.diary-heading { display: grid; grid-template-columns: minmax(0, 1fr) minmax(145px, auto); gap: 14px; }
label { display: grid; gap: 6px; color: var(--ink-2); font-size: 14px; font-weight: 600; min-width: 0; }
input, textarea { width: 100%; padding: 10px 11px; border: 1px solid var(--line-strong); background: var(--bg); border-radius: var(--radius); font: 16px/1.6 var(--font-sans); color: var(--ink); }
textarea { resize: vertical; line-height: 1.85; }
.writing-field, .photo-field { margin-top: 18px; }
.kept-note { margin-top: 10px; color: var(--muted); font-size: 12px; }
.form-actions { display: flex; flex-wrap: wrap; justify-content: flex-end; gap: 8px; margin-top: 21px; }
.validation { margin-top: 10px; color: var(--danger); }
@media (max-width: 620px) { .diary-heading { grid-template-columns: 1fr; } }
</style>
