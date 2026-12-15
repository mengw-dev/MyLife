<script setup lang="ts">
import DateField from '@/shared/components/DateField.vue'
import EditorTimelinePreview from '@/modules/timeline/components/EditorTimelinePreview.vue'
import type { StudyRecordFormInitialValues, StudyRecordFormSubmission } from '../types/study-record-form'
import { computed, onMounted, reactive, ref, watch } from 'vue'
import { validDateKey } from '@/shared/utils/date'
import LifeStageSelect from '@/modules/life-stage/components/LifeStageSelect.vue'
import RelatedRecordSelect from '@/modules/library/RelatedRecordSelect.vue'

import { studyApi } from '../api/study.api'
import RecordVersionReview from '@/shared/components/RecordVersionReview.vue'
import { useRecordDraft } from '@/shared/composables/useRecordDraft'

const props = defineProps<{ versionConflict?: boolean; draftKey: string; mode: 'create' | 'edit'; initial: StudyRecordFormInitialValues | null; submitting?: boolean; locked?: boolean }>()
const emit = defineEmits<{
  reviewed: []
  dirty: [value: boolean]
  submit: [submission: StudyRecordFormSubmission]
  cancel: []
}>()
const form = reactive({
  title: props.initial?.title ?? '', content: props.initial?.content ?? '',
  understanding: props.initial?.understanding ?? '', questions: props.initial?.questions ?? '',
  studyDate: props.initial?.studyDate ?? '',
  stageId: props.initial?.stageId ?? '',
  noteId: props.initial?.noteId ?? '',
})
const readVersion = ref(props.initial?.version ?? null)
const expectedVersion = ref(readVersion.value)
const draftNotice = useRecordDraft(props.draftKey, form, expectedVersion)
watch(() => !!draftNotice.value, value => emit('dirty', value), { immediate: true, flush: 'sync' })
const needsReview = computed(() => props.mode === 'edit'
  && (props.versionConflict || expectedVersion.value === null || expectedVersion.value !== readVersion.value))

async function loadReview(id: string) {
  const row = await studyApi.get(id)
  return {
    version: row.version,
    fields: {
      标题: row.title, 日期: row.studyDate, 学习内容: row.content,
      我的理解: row.understanding, 疑问: row.questions,
      关联笔记: row.noteTitleSnapshot ?? row.noteId, 阶段编号: row.stageId,
    },
  }
}

function reviewVersion(version: number) {
  readVersion.value = version
  expectedVersion.value = version
  emit('reviewed')
}
const error = ref('')
const contentInput = ref<HTMLTextAreaElement>()
onMounted(() => { if (props.mode === 'create') contentInput.value?.focus({ preventScroll: true }) })

function submitStudyRecord() {
  if (needsReview.value || props.submitting || props.locked) return
  error.value = ''
  if (!form.content.trim() || !validDateKey(form.studyDate)) {
    error.value = '请填写学习内容和有效日期。'
    return
  }
  const request = {
    title: form.title.trim() || null, content: form.content,
    understanding: form.understanding.trim() || null, questions: form.questions.trim() || null, studyDate: form.studyDate,
    noteId: form.noteId || null, stageId: form.stageId || null,
  }
  if (props.mode === 'create') emit('submit', { mode: 'create', request })
  else if (expectedVersion.value !== null) {
    emit('submit', { mode: 'edit', request: { ...request, expectedVersion: expectedVersion.value } })
  }
}
</script>

<template>
  <form class="editor-fields" @submit.prevent="submitStudyRecord">
    <EditorTimelinePreview inline :edit="{
      level: 'day', type: 'study', date: form.studyDate, originDate: initial?.id ? initial.studyDate : undefined,
      id: initial?.id, createdAt: initial?.createdAt, title: form.title, content: form.content,
      dirty: !!draftNotice,
    }" />
    <RecordVersionReview v-if="needsReview && initial?.id" :id="initial.id" :load="loadReview" @reviewed="reviewVersion" />
    <fieldset :disabled="submitting || locked">
      <div class="editor-pair heading-fields">
        <label>标题<input v-model="form.title" maxlength="200" placeholder="可选，一句话概括"></label>
        <label>学习日期<DateField v-model="form.studyDate" label="学习日期" required :disabled="submitting || locked" /></label>
      </div>
      <label>学习内容<textarea ref="contentInput" v-model="form.content" maxlength="100000" rows="4" required placeholder="今天学到了什么？"></textarea></label>
      <div class="editor-pair">
        <label>我的理解<textarea v-model="form.understanding" maxlength="100000" rows="2" placeholder="用自己的话写下来"></textarea></label>
        <label>还想弄明白<textarea v-model="form.questions" maxlength="100000" rows="2"></textarea></label>
      </div>
      <details :open="!!initial?.stageId || !!initial?.noteId">
        <summary class="disclosure-row">人生阶段 · 关联知识笔记</summary>
        <LifeStageSelect v-model="form.stageId" :disabled="submitting || locked" />
        <RelatedRecordSelect v-model="form.noteId" kind="note" :disabled="submitting || locked" />
      </details>
    </fieldset>
    <p v-if="draftNotice" role="status">{{ draftNotice }}</p>
    <p v-if="error" class="editor-error" role="alert">{{ error }}</p>
    <div class="editor-actions">
      <button type="button" class="quiet-button" :disabled="submitting || locked" @click="$emit('cancel')">取消</button>
      <button type="submit" class="primary-link" :disabled="needsReview || submitting || locked">{{ locked ? '结果待确认' : submitting ? '正在保存…' : mode === 'create' ? '新增学习记录' : '保存学习记录' }}</button>
    </div>
  </form>
</template>
