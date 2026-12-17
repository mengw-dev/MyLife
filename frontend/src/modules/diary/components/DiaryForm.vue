<script setup lang="ts">
import DateField from '@/shared/components/DateField.vue'
import WeatherPicker from './WeatherPicker.vue'
import EditorTimelinePreview from '@/modules/timeline/components/EditorTimelinePreview.vue'
import type { DiaryFormInitialValues, DiaryFormSubmission } from '../types/diary-form'
import { computed, onBeforeUnmount, onMounted, reactive, ref, watch } from 'vue'
import { forgetDraft, keepDraft, readDraft, type WrittenFields } from '../draft'
import LifeStageSelect from '@/modules/life-stage/components/LifeStageSelect.vue'
import { trialIllustrationUrl } from '@/shared/utils/media'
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
const removeIllustration = ref(!!restored?.removeIllustration)
const illustration = computed(() => removeIllustration.value ? null : baseline.value.illustrationId ?? null)
const photoCount = computed(() => form.mediaIds.length + Number(!!illustration.value))
const photosOpen = ref(!!photoCount.value || removeIllustration.value)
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

watch(() => [form.title, form.content, form.recordDate, form.weatherCode, form.stageId, form.mediaIds.join(','), removeIllustration.value, expectedVersion.value, needsVersionReview.value], () => {
  if (props.locked || props.submitting) return
  const original = baseline.value
  const changed = needsVersionReview.value || form.title !== original.title || form.content !== original.content
    || (form.weatherCode ?? null) !== (original.weatherCode ?? null)
    || form.recordDate !== original.recordDate || form.stageId !== original.stageId
    || (!!original.illustrationId && removeIllustration.value)
    || form.mediaIds.join(',') !== original.mediaIds.join(',')
  if (changed) {
    const saved = keepDraft(props.draftKey, { ...form, removeIllustration: removeIllustration.value, expectedVersion: expectedVersion.value })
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
    emit('submit', {
      mode: 'edit',
      request: {
        ...request, expectedVersion: expectedVersion.value,
        ...(baseline.value.illustrationId && removeIllustration.value ? { removeIllustration: true } : {}),
      },
    })
  }
}
</script>

<template>
  <form class="diary-form book-paper" @submit.prevent="submitDiary">
    <EditorTimelinePreview :edit="{
      level: 'day', type: 'diary', date: form.recordDate, originDate: baseline.id ? baseline.recordDate : undefined,
      id: baseline.id, createdAt: baseline.createdAt, title: form.title.trim() || suggestedTitle, content: form.content,
      originalWeather: baseline.weatherCode, originalCover: baseline.mediaIds[0],
      coverMediaId: form.mediaIds[0], illustrationId: illustration, weatherCode: form.weatherCode, dirty: preview.hasDraft,
    }" />
    <DiaryVersionReview v-if="needsVersionReview && initial.id" :id="initial.id" :draft-stage-id="form.stageId"
      :disabled="submitting || locked || uploading" @reviewed="reviewVersion" />
    <fieldset :disabled="submitting || locked">
      <div class="diary-heading">
        <DateField v-model="form.recordDate" label="记录日期" inline required :disabled="submitting || locked" />
        <WeatherPicker v-model="form.weatherCode" />
        <span class="diary-kind">生活日记</span>
      </div>
      <input v-model="form.title" class="writing-title" aria-label="日记标题" :required="mode === 'edit'" maxlength="200"
        :placeholder="mode === 'edit' ? '填写日记标题' : suggestedTitle || '标题（选填）'">
      <textarea ref="bodyInput" v-model="form.content" aria-label="正文" required maxlength="100000" rows="6"
        placeholder="写下今天想记住的事…" />
      <div class="diary-extras">
        <details class="photo-field" :open="photosOpen" @toggle="photosOpen = ($event.target as HTMLDetailsElement).open">
          <summary class="disclosure-row">照片<span v-if="photoCount">{{ photoCount }} 张</span></summary>
          <AttachmentPicker v-model="form.mediaIds" replaceable :illustration="trialIllustrationUrl(illustration, 'small')"
            :disabled="submitting || locked" @remove-illustration="removeIllustration = true"
            @uploading="busy => { uploading = busy; emit('uploading', busy) }" />
          <button v-if="baseline.illustrationId && removeIllustration" type="button" class="quiet-button"
            :disabled="uploading" @click="removeIllustration = false">恢复示例插图</button>
        </details>
      </div>
    </fieldset>
    <p v-if="draftNote && !locked" class="kept-note" role="status">{{draftNote}}</p>
    <p v-if="validation" class="validation" role="alert">{{ validation }}</p>
    <div class="form-actions">
      <LifeStageSelect v-model="form.stageId" class="stage-field" empty-label="未关联" :disabled="submitting || locked" />
      <button type="button" class="quiet-button" :disabled="submitting || uploading" @click="emit('cancel')">取消</button>
      <button type="submit" class="primary-link" :disabled="submitting || locked || uploading || needsVersionReview || cloudConflict">{{ submitting ? '正在保存…' : '保存日记' }}</button>
    </div>
  </form>
</template>

<style scoped>
.diary-form {
  padding:clamp(20px,3.5vh,36px) clamp(26px,5vw,76px);
  border:1px solid var(--line); border-radius:var(--radius-card);
  background:var(--paper-background);
  box-shadow:var(--paper-shadow), var(--shadow-card);
}
fieldset { border: 0; padding: 0; margin: 0; min-inline-size: 0; }
.diary-kind { margin-inline-start:auto; color:var(--muted); font:var(--type-meta); }
@media (max-width:700px) {
  .diary-kind { display:none; }
}
.diary-heading { display:flex; align-items:center; gap:16px; flex-wrap:wrap; }
input, textarea { max-width:100%; border:0; padding:0; background:none; color:var(--ink); }
.writing-title { width:100%; padding:10px 0 16px; border-bottom:1px solid var(--line); font:600 clamp(23px,2.4vw,30px)/1.45 var(--font-serif); }
.writing-title:focus { border-color:var(--accent); outline:0; }
textarea { display:block; width:100%; min-height:clamp(155px,25dvh,360px); margin:16px 0; resize:none; field-sizing:content; overflow-y:hidden; scroll-margin-block:96px; font:var(--type-reading); caret-color:var(--accent); }
textarea:focus { outline:0; box-shadow:none; }
textarea:focus-visible { outline:1px solid var(--line); outline-offset:6px; }
.diary-form:has(.photo-field[open]) textarea { min-height:clamp(84px,13dvh,172px); }
.diary-extras { display:grid; grid-template-columns:minmax(0,1fr); gap:14px; align-items:start; }
.stage-field { width:min(228px,100%); margin-right:auto; display:flex; gap:10px; align-items:center; flex-wrap:wrap; }
.stage-field :deep(label) { font:var(--type-meta); white-space:nowrap; }
.stage-field :deep(.el-select) { margin:0; flex:1; min-width:116px; }
.photo-field { min-width:0; }
.photo-field .disclosure-row { min-height:36px; }
.photo-field summary { justify-content:flex-start; width:fit-content; }
.photo-field summary::before { content:''; width:14px; height:10px; border:1px solid; border-radius:3px; background:linear-gradient(135deg,transparent 55%,currentColor 56% 62%,transparent 63%); }
.form-actions .quiet-button { border-color:transparent; background:none; }
.kept-note { margin-top: 10px; color: var(--muted); font-size: 12px; }
.form-actions { display: flex; flex-wrap: wrap; justify-content: flex-end; gap: 8px; align-items:center; }
.validation { margin-top: 10px; color: var(--danger); }
@media (max-width:620px) {
  .diary-form { padding:16px; border-radius:18px; }
  .stage-field { width:100%; }
  textarea { min-height:24dvh; }
}
.photo-field summary span { color:var(--muted); font:var(--type-meta); }
.photo-field[open] { padding-bottom:4px; }
.form-actions { position:sticky; bottom:0; margin:10px 0 0; border-top:1px solid var(--line); padding:14px 0 8px; z-index:1; background:color-mix(in srgb,var(--surface) 92%,transparent); backdrop-filter:blur(10px); }
</style>
