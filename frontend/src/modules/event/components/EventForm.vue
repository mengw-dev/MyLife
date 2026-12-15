<script setup lang="ts">
import DateField from '@/shared/components/DateField.vue'
import EditorTimelinePreview from '@/modules/timeline/components/EditorTimelinePreview.vue'
import { computed, onMounted, reactive, ref, watch } from 'vue'
import { validDateKey } from '@/shared/utils/date'
import LifeStageSelect from '@/modules/life-stage/components/LifeStageSelect.vue'
import RelatedRecordSelect from '@/modules/library/RelatedRecordSelect.vue'
import AttachmentPicker from '@/shared/components/AttachmentPicker.vue'
import type { EventFormInitialValues, EventFormSubmission } from '../types/event-form'

import { eventApi } from '../api/event.api'
import RecordVersionReview from '@/shared/components/RecordVersionReview.vue'
import { useRecordDraft } from '@/shared/composables/useRecordDraft'

const props = defineProps<{
  versionConflict?: boolean; draftKey: string; mode: 'create' | 'edit'
  initial: EventFormInitialValues | null
  submitting?: boolean
  locked?: boolean
}>()
const emit = defineEmits<{
  reviewed: []
  dirty: [value: boolean]
  submit: [submission: EventFormSubmission]
  cancel: []
  uploading: [busy: boolean]
}>()
const form = reactive({
  title: props.initial?.title ?? '',
  description: props.initial?.description ?? '',
  eventDate: props.initial?.eventDate ?? '',
  mediaIds: [...(props.initial?.mediaIds ?? [])],
  stageId: props.initial?.stageId ?? '',
  diaryId: props.initial?.diaryId ?? '',
})
const readVersion = ref(props.initial?.version ?? null)
const expectedVersion = ref(readVersion.value)
const draftNotice = useRecordDraft(props.draftKey, form, expectedVersion)
watch(() => !!draftNotice.value, value => emit('dirty', value), { immediate: true, flush: 'sync' })
const needsReview = computed(() => props.mode === 'edit'
  && (props.versionConflict || expectedVersion.value === null || expectedVersion.value !== readVersion.value))

async function loadReview(id: string) {
  const row = await eventApi.get(id)
  return {
    version: row.version,
    fields: {
      标题: row.title, 日期: row.eventDate, 描述: row.description,
      日记编号: row.diaryId, 阶段编号: row.stageId, 照片编号: row.mediaIds.join('、'),
    },
  }
}

function reviewVersion(version: number) {
  readVersion.value = version
  expectedVersion.value = version
  emit('reviewed')
}
const error = ref('')
const uploading = ref(false)
const titleInput = ref<HTMLInputElement>()
onMounted(() => { if (props.mode === 'create') titleInput.value?.focus({ preventScroll: true }) })

function submitEvent() {
  if (needsReview.value || props.submitting || props.locked || uploading.value) return
  error.value = ''
  if (!form.title.trim() || !validDateKey(form.eventDate)) {
    error.value = '请填写事件标题和有效日期。'
    return
  }
  const request = {
    title: form.title.trim(),
    description: form.description.trim() || null,
    eventDate: form.eventDate,
    mediaIds: [...form.mediaIds],
    stageId: form.stageId || null,
    diaryId: form.diaryId || null,
  }
  if (props.mode === 'create') emit('submit', { mode: 'create', request })
  else if (expectedVersion.value !== null) {
    emit('submit', { mode: 'edit', request: { ...request, expectedVersion: expectedVersion.value } })
  }
}
</script>

<template>
  <form class="editor-fields" @submit.prevent="submitEvent">
    <EditorTimelinePreview inline :edit="{
      level: 'day', type: 'event', date: form.eventDate, originDate: initial?.id ? initial.eventDate : undefined,
      id: initial?.id, createdAt: initial?.createdAt, title: form.title, content: form.description,
      coverMediaId: form.mediaIds[0], dirty: !!draftNotice,
    }" />
    <RecordVersionReview v-if="needsReview && initial?.id" :id="initial.id" :load="loadReview" @reviewed="reviewVersion" />
    <fieldset :disabled="submitting || locked">
      <div class="editor-pair heading-fields">
        <label>事件标题<input ref="titleInput" v-model="form.title" maxlength="200" required placeholder="一件值得记住的事"></label>
        <label>事件日期<DateField v-model="form.eventDate" label="事件日期" required :disabled="submitting || locked" /></label>
      </div>
      <label>描述<textarea v-model="form.description" maxlength="100000" rows="4" placeholder="补充一些细节"></textarea></label>
      <div><span class="field-label">照片</span><AttachmentPicker v-model="form.mediaIds" :disabled="submitting || locked"
        @uploading="busy => { uploading = busy; emit('uploading', busy) }" /></div>
      <details :open="!!initial?.stageId || !!initial?.diaryId">
        <summary class="disclosure-row">人生阶段 · 关联日记</summary>
        <LifeStageSelect v-model="form.stageId" :disabled="submitting || locked" />
        <RelatedRecordSelect v-model="form.diaryId" kind="diary" :disabled="submitting || locked" />
      </details>
    </fieldset>
    <p v-if="draftNotice" role="status">{{ draftNotice }}</p>
    <p v-if="error" class="editor-error" role="alert">{{ error }}</p>
    <div class="editor-actions">
      <button type="button" class="quiet-button" :disabled="submitting || locked || uploading" @click="$emit('cancel')">取消</button>
      <button type="submit" class="primary-link" :disabled="needsReview || submitting || locked || uploading">{{ locked ? '结果待确认' : submitting ? '正在保存…' : mode === 'create' ? '新增事件' : '保存事件' }}</button>
    </div>
  </form>
</template>
