<script setup lang="ts">
import WeatherPicker from './WeatherPicker.vue'
import EditorTimelinePreview from '@/modules/timeline/components/EditorTimelinePreview.vue'
import type { DiaryFormInitialValues, DiaryFormSubmission } from '../types/diary-form'
import { computed, onBeforeUnmount, onMounted, reactive, ref, watch } from 'vue'
import { forgetDraft, keepDraft, readDraft, type WrittenFields } from '../draft'
import LifeStageSelect from '@/modules/life-stage/components/LifeStageSelect.vue'
import AttachmentPicker from '@/shared/components/AttachmentPicker.vue'
import { usePreviewStore } from '@/stores/preview'
import { validDateKey } from '@/shared/utils/date'
import type { Diary } from '@/shared/types/entities'
import DiaryVersionReview from './DiaryVersionReview.vue'
import type { DiaryDraftFields } from '../api/diaryDraft.api'

const props = defineProps<{
  draftKey: string
  mode: 'create' | 'edit'
  initial: DiaryFormInitialValues
  submitting?: boolean
  locked?: boolean
  versionConflict?: boolean
  cloudConflict?: boolean
  restoredCloud?: WrittenFields
}>()
const emit = defineEmits<{
  submit: [submission: DiaryFormSubmission]
  cancel: []
  uploading: [busy: boolean]
  reviewedVersion: []
  draftChanged: [fields: DiaryDraftFields | null]
}>()
const preview = usePreviewStore()
const form = reactive({ ...props.initial, mediaIds: [...props.initial.mediaIds] })
const restored = props.restoredCloud ?? readDraft(props.draftKey)
if (restored) Object.assign(form, restored)
const baseline = ref(props.initial)
const expectedVersion = ref(restored ? restored.expectedVersion ?? null : props.initial.version ?? null)
const needsVersionReview = computed(() => props.mode === 'edit'
  && (props.versionConflict || expectedVersion.value === null || expectedVersion.value !== baseline.value.version))

function reviewVersion(latest: Diary) {
  baseline.value = { ...latest, stageId: latest.stageId ?? '' }
  expectedVersion.value = latest.version
  emit('reviewedVersion')
}
const draftNote = ref('')
const bodyInput = ref<HTMLTextAreaElement>()
// 旧浏览器无法按正文自动撑高时，仅在文字或排版宽度改变时重新量高。
let observer: ResizeObserver | undefined
function fitPaper() {
  const field = bodyInput.value
  if (!field || CSS.supports('field-sizing', 'content')) return
  field.style.height = 'auto'
  field.style.height = field.scrollHeight + 'px'
}
onMounted(() => {
  if (!bodyInput.value || CSS.supports('field-sizing', 'content')) return
  let width = 0
  observer = new ResizeObserver(([entry]) => {
    if (entry.contentRect.width === width) return
    width = entry.contentRect.width
    fitPaper()
  })
  observer.observe(bodyInput.value)
})
watch(() => form.content, fitPaper, { flush: 'post' })
onBeforeUnmount(() => observer?.disconnect())
onMounted(() => { if (props.mode === 'create') bodyInput.value?.focus({preventScroll:true}) })
const suggestedTitle = computed(() => Array.from(form.content.trim().split(/[。！？\n]/u)[0] || form.content.trim()).slice(0,32).join(''))
const uploading = ref(false)
const validation = ref('')

watch(() => [form.title, form.content, form.recordDate, form.weatherCode, form.stageId, form.mediaIds.join(','), expectedVersion.value, needsVersionReview.value], () => {
  if (props.locked || props.submitting) return
  const original = baseline.value
  const changed = needsVersionReview.value || form.title !== original.title || form.content !== original.content
    || (form.weatherCode ?? null) !== (original.weatherCode ?? null)
    || form.recordDate !== original.recordDate || form.stageId !== original.stageId
    || form.mediaIds.join(',') !== original.mediaIds.join(',')
  if (changed) {
    const saved = keepDraft(props.draftKey, { ...form, expectedVersion: expectedVersion.value })
    draftNote.value = saved ? (restored && form.content === restored.content ? '已恢复本标签页草稿' : '草稿已在本标签页保留') : '草稿仅在当前页面，请保存后离开'
  } else {
    forgetDraft(props.draftKey)
    draftNote.value = ''
  }
  preview.setDraft(changed ? {
    kind: 'diary', mode: props.mode, id: form.id, date: form.recordDate,
    originDate: props.mode === 'edit' ? original.recordDate : undefined,
    title: form.title, content: form.content, mediaIds: [...form.mediaIds],
  } : null)
  emit('draftChanged', changed ? {
    title: form.title, content: form.content, recordDate: form.recordDate,
    weatherCode: form.weatherCode ?? null,
    stageId: form.stageId || null, mediaIds: [...form.mediaIds],
    baseVersion: props.mode === 'edit' ? expectedVersion.value : null,
  } : null)
}, { immediate: true })

function submitDiary() {
  if (props.locked || props.submitting || uploading.value || needsVersionReview.value || props.cloudConflict) return
  validation.value = ''
  const title = form.title.trim() || (props.mode === 'create' ? suggestedTitle.value : '')
  if (!title || !form.content.trim() || !validDateKey(form.recordDate)) {
    validation.value = '请填写标题、正文和有效的记录日期。'
    return
  }
  const request = {
    title, content: form.content, recordDate: form.recordDate,
    weatherCode: form.weatherCode ?? null,
    stageId: form.stageId || null, mediaIds: [...form.mediaIds],
  }
  if (props.mode === 'create') {
    emit('submit', { mode: 'create', request })
  } else if (expectedVersion.value !== null) {
    emit('submit', { mode: 'edit', request: { ...request, expectedVersion: expectedVersion.value } })
  }
}
</script>

<template>
  <form class="diary-form" @submit.prevent="submitDiary">
    <EditorTimelinePreview :edit="{
      level: 'day', type: 'diary', date: form.recordDate, originDate: baseline.id ? baseline.recordDate : undefined,
      id: baseline.id, createdAt: baseline.createdAt, title: form.title.trim() || suggestedTitle, content: form.content,
      coverMediaId: form.mediaIds[0], weatherCode: form.weatherCode, dirty: preview.hasDraft,
    }" />
    <DiaryVersionReview v-if="needsVersionReview && initial.id" :id="initial.id" :draft-stage-id="form.stageId"
      :disabled="submitting || locked || uploading" @reviewed="reviewVersion" />
    <fieldset :disabled="submitting || locked">
      <div class="diary-heading">
        <input v-model="form.recordDate" aria-label="记录日期" type="date" min="1000-01-01" max="9999-12-31" required>
        <WeatherPicker v-model="form.weatherCode" />
        <span class="diary-kind">生活日记</span>
      </div>
      <input v-model="form.title" class="writing-title" aria-label="日记标题" :required="mode === 'edit'" maxlength="200"
        :placeholder="mode === 'edit' ? '填写日记标题' : suggestedTitle || '标题（选填）'">
      <textarea ref="bodyInput" v-model="form.content" aria-label="正文" required maxlength="100000" rows="6"
        placeholder="写下今天想记住的事…" />
      <details class="photo-field"><summary class="disclosure-row">照片<span v-if="form.mediaIds.length">{{ form.mediaIds.length }} 张</span></summary>
        <AttachmentPicker v-model="form.mediaIds" :disabled="submitting || locked" @uploading="busy => { uploading = busy; emit('uploading', busy) }" />
      </details>
      <LifeStageSelect v-model="form.stageId" class="stage-field" empty-label="未选择" :disabled="submitting || locked" />
    </fieldset>
    <p v-if="draftNote && !locked" class="kept-note" role="status">{{draftNote}}</p>
    <p v-if="validation" class="validation" role="alert">{{ validation }}</p>
    <div class="form-actions">
      <button type="button" class="quiet-button" :disabled="submitting || uploading" @click="emit('cancel')">取消</button>
      <button type="submit" class="primary-link" :disabled="submitting || locked || uploading || needsVersionReview || cloudConflict">{{ submitting ? '正在保存…' : '保存日记' }}</button>
    </div>
  </form>
</template>

<style scoped>
.diary-form { padding:clamp(22px,3.5vw,38px); border:1px solid var(--line); border-radius:24px; background:var(--surface); }
fieldset { border: 0; padding: 0; margin: 0; min-inline-size: 0; }
.diary-kind { margin-inline-start:auto; color:var(--muted); font:var(--type-meta); }
@media (max-width:700px) {
  .diary-kind { display:none; }
}
.diary-heading { display:flex; align-items:center; gap:16px; flex-wrap:wrap; }
input, textarea { max-width:100%; border:0; padding:0; background:none; color:var(--ink); }
input[type=date] { color:var(--warm); min-height:44px; font:600 15px/1.5 var(--font-sans); }
.writing-title { width:100%; padding:10px 0 16px; border-bottom:1px solid var(--line); font:600 clamp(23px,2.4vw,30px)/1.45 var(--font-serif); }
.writing-title:focus { border-color:var(--accent); outline:0; }
textarea { display:block; width:100%; min-height:clamp(210px,31dvh,460px); margin:16px 0; resize:none; field-sizing:content; overflow-y:hidden; scroll-margin-block:96px; font:var(--type-reading); caret-color:var(--accent); }
textarea:focus { outline:0; box-shadow:none; }
textarea:focus-visible { outline:1px solid var(--line); outline-offset:6px; }
.stage-field { float:right; max-width:64%; }
.stage-field :deep(label) { display:flex; align-items:center; font:var(--type-meta); white-space:nowrap; }
.stage-field :deep(select) { border:none; min-width:0; background:transparent; width:auto; max-width:13em; color:var(--ink-2); }
.photo-field:not([open]) { float:left; }
.photo-field[open] { margin-bottom:14px; }
.photo-field summary { justify-content:flex-start; width:fit-content; }
.photo-field summary::before { content:''; width:14px; height:10px; border:1px solid; border-radius:3px; background:linear-gradient(135deg,transparent 55%,currentColor 56% 62%,transparent 63%); }
.form-actions .quiet-button { border-color:transparent; background:none; }
.kept-note { margin-top: 10px; color: var(--muted); font-size: 12px; }
.form-actions { display: flex; flex-wrap: wrap; justify-content: flex-end; gap: 8px; margin-top: 21px; }
.validation { margin-top: 10px; color: var(--danger); }
@media (max-width:620px) {
  .diary-form { padding:16px; border-radius:18px; }
  .stage-field { float:none; max-width:100%; clear:both; }
  .stage-field :deep(label) { justify-content:space-between; }
  textarea { min-height:32dvh; }
}
.photo-field summary span { color:var(--muted); font:var(--type-meta); }
.photo-field[open] { padding-bottom:12px; }
.form-actions { position:sticky; bottom:0; margin:10px -8px -8px; border-top:1px solid var(--line); padding:14px 8px 8px; z-index:1; background:color-mix(in srgb,var(--surface) 92%,transparent); backdrop-filter:blur(10px); }
</style>
