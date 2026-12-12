<script setup lang="ts">
import EditorTimelinePreview from '@/modules/timeline/components/EditorTimelinePreview.vue'
import type { StudyRecordFormInitialValues } from '../types/study-record-form'
import { computed, onMounted, reactive, ref } from 'vue'
import { validDateKey } from '@/shared/utils/date'
import LifeStageSelect from '@/modules/life-stage/components/LifeStageSelect.vue'
import RelatedRecordSelect from '@/modules/library/RelatedRecordSelect.vue'
import type { StudyRecordSaveRequest } from '../api/study.api'

import RecordVersionReview from '@/shared/components/RecordVersionReview.vue'
import { useRecordDraft } from '@/shared/composables/useRecordDraft'

const props = defineProps<{ versionConflict?: boolean; draftKey: string; mode: 'create' | 'edit'; initial: StudyRecordFormInitialValues | null; submitting?: boolean; locked?: boolean }>()
const emit = defineEmits<{ reviewed: []; submit: [payload: StudyRecordSaveRequest]; cancel: []; associationChanged: [] }>()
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
const needsReview = computed(() => props.mode === 'edit'
  && (props.versionConflict || expectedVersion.value === null || expectedVersion.value !== readVersion.value))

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
  emit('submit', {
    ...(props.mode === 'edit' && expectedVersion.value !== null ? { expectedVersion: expectedVersion.value } : {}),
    title: form.title.trim() || null, content: form.content,
    understanding: form.understanding.trim() || null, questions: form.questions.trim() || null, studyDate: form.studyDate,
    noteId: form.noteId || null, stageId: form.stageId || null,
  })
}
</script>

<template>
  <form class="editor-fields" @submit.prevent="submitStudyRecord">
    <EditorTimelinePreview inline :edit="{
      level: 'day', type: 'study', date: form.studyDate, originDate: initial?.id ? initial.studyDate : undefined,
      id: initial?.id, createdAt: initial?.createdAt, title: form.title, content: form.content,
      dirty: !!draftNotice,
    }" />
    <RecordVersionReview v-if="needsReview && initial?.id" type="study" :id="initial.id" @reviewed="reviewVersion" />
    <fieldset :disabled="submitting || locked">
      <div class="editor-pair heading-fields">
        <label>标题<input v-model="form.title" maxlength="200" placeholder="可选，一句话概括"></label>
        <label>学习日期<input v-model="form.studyDate" type="date" min="1000-01-01" max="9999-12-31" required></label>
      </div>
      <label>学习内容<textarea ref="contentInput" v-model="form.content" maxlength="100000" rows="4" required placeholder="今天学到了什么？"></textarea></label>
      <div class="editor-pair">
        <label>我的理解<textarea v-model="form.understanding" maxlength="100000" rows="2" placeholder="用自己的话写下来"></textarea></label>
        <label>还想弄明白<textarea v-model="form.questions" maxlength="100000" rows="2"></textarea></label>
      </div>
      <details :open="!!initial?.stageId || !!initial?.noteId">
        <summary class="disclosure-row">人生阶段 · 关联知识笔记</summary>
        <LifeStageSelect v-model="form.stageId" :disabled="submitting || locked" />
        <RelatedRecordSelect v-model="form.noteId" kind="note" :disabled="submitting || locked"
        @update:model-value="emit('associationChanged')" />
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
