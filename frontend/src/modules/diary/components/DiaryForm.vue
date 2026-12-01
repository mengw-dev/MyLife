<script setup lang="ts">
import type { DiaryFormInitialValues } from '../types/diary-form'
import { computed, onMounted, reactive, ref, watch } from 'vue'
import { forgetDraft, keepDraft, readDraft } from '../draft'
import LifeStageSelect from '@/modules/life-stage/components/LifeStageSelect.vue'
import AttachmentPicker from '@/shared/components/AttachmentPicker.vue'
import { usePreviewStore } from '@/stores/preview'
import { validDateKey } from '@/shared/utils/date'
import type { DiarySaveRequest } from '../api/diary.api'

const props = defineProps<{
  draftKey: string
  mode: 'create' | 'edit'
  initial: DiaryFormInitialValues
  submitting?: boolean
  locked?: boolean
}>()
const emit = defineEmits<{ submit: [payload: DiarySaveRequest]; cancel: []; uploading: [busy: boolean] }>()
const preview = usePreviewStore()
const form = reactive({ ...props.initial, mediaIds: [...props.initial.mediaIds] })
const restored = readDraft(props.draftKey)
if (restored) Object.assign(form, restored)
const draftNote = ref('')
const bodyInput = ref<HTMLTextAreaElement>()
onMounted(() => { if (props.mode === 'create') bodyInput.value?.focus({preventScroll:true}) })
const suggestedTitle = computed(() => Array.from(form.content.trim().split(/[。！？\n]/u)[0] || form.content.trim()).slice(0,32).join(''))
const uploading = ref(false)
const validation = ref('')

watch(() => [form.title, form.content, form.recordDate, form.stageId, form.mediaIds.join(',')], () => {
  if (props.locked || props.submitting) return
  const changed = form.title !== props.initial.title || form.content !== props.initial.content
    || form.recordDate !== props.initial.recordDate || form.stageId !== props.initial.stageId
    || form.mediaIds.join(',') !== props.initial.mediaIds.join(',')
  if (changed) {
    const saved = keepDraft(props.draftKey, form)
    draftNote.value = saved ? (restored && form.content === restored.content ? '已恢复本标签页草稿' : '草稿已在本标签页保留') : '草稿仅在当前页面，请保存后离开'
  } else {
    forgetDraft(props.draftKey)
    draftNote.value = ''
  }
  preview.setDraft(changed ? {
    kind: 'diary', mode: props.mode, id: form.id, date: form.recordDate,
    originDate: props.mode === 'edit' ? props.initial.recordDate : undefined,
    title: form.title, content: form.content, mediaIds: [...form.mediaIds],
  } : null)
}, { immediate: true })

function submitDiary() {
  if (props.locked || props.submitting || uploading.value) return
  validation.value = ''
  const title = form.title.trim() || (props.mode === 'create' ? suggestedTitle.value : '')
  if (!title || !form.content.trim() || !validDateKey(form.recordDate)) {
    validation.value = '请填写标题、正文和有效的记录日期。'
    return
  }
  emit('submit', {
    title, content: form.content, recordDate: form.recordDate,
    stageId: form.stageId || null, mediaIds: [...form.mediaIds],
  })
}
</script>

<template>
  <form class="diary-form" @submit.prevent="submitDiary">
    <fieldset :disabled="submitting || locked">
      <div class="diary-heading">
        <label>标题<input v-model="form.title" :required="mode === 'edit'"  maxlength="200" :placeholder="mode === 'edit' ? '填写日记标题' : suggestedTitle || '留空时从正文生成'" ></label>
        <label>记录日期<input v-model="form.recordDate" type="date" min="1000-01-01" max="9999-12-31" required></label>
      </div>
      <label class="writing-field">正文<textarea ref="bodyInput" v-model="form.content" required maxlength="100000" rows="6" placeholder="写下一件你愿意在以后想起的事。"></textarea></label>
      <details class="photo-field"><summary class="disclosure-row">照片<span v-if="form.mediaIds.length">{{ form.mediaIds.length }} 张</span></summary>
        <AttachmentPicker v-model="form.mediaIds" :disabled="submitting || locked" @uploading="busy => { uploading = busy; emit('uploading', busy) }" />
      </details>
      <LifeStageSelect v-model="form.stageId" class="stage-field" :disabled="submitting || locked" />
    </fieldset>
    <p v-if="draftNote && !locked" class="kept-note" role="status">{{draftNote}}</p>
    <p v-if="validation" class="validation" role="alert">{{ validation }}</p>
    <div class="form-actions">
      <button type="button" class="quiet-button" :disabled="submitting || uploading" @click="emit('cancel')">取消</button>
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
.writing-field, .photo-field, .stage-field { margin-top: 18px; }
.kept-note { margin-top: 10px; color: var(--muted); font-size: 12px; }
.form-actions { display: flex; flex-wrap: wrap; justify-content: flex-end; gap: 8px; margin-top: 21px; }
.validation { margin-top: 10px; color: var(--danger); }
@media (max-width: 620px) { .diary-heading { grid-template-columns: 1fr; } }
.photo-field { padding:0 12px; background:var(--bg); border-radius:var(--radius); }
.photo-field summary span { color:var(--muted); font:var(--type-meta); }
.photo-field[open] { padding-bottom:12px; }
.form-actions { position:sticky; bottom:0; background:var(--surface); padding-block:10px; z-index:1; }
</style>
