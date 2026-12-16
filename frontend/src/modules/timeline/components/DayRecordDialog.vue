<script setup lang="ts">
import { computed, onBeforeUnmount, ref } from 'vue'
import { ElDialog, ElMessageBox } from 'element-plus'
import '@/styles/dialog.css'
import { useAuthStore } from '@/stores/auth'
import { usePreviewStore } from '@/stores/preview'
import { ApiError } from '@/shared/api/http'
import { useUnsavedGuard } from '@/shared/composables/useUnsavedGuard'
import { useResource } from '@/shared/composables/useResource'
import ResourceState from '@/shared/components/ResourceState.vue'
import DiaryForm from '@/modules/diary/components/DiaryForm.vue'
import type { DiaryFormSubmission } from '@/modules/diary/types/diary-form'
import { diaryApi, isDiaryVersionConflict } from '@/modules/diary/api/diary.api'
import { useDiaryCreation } from '@/modules/diary/useDiaryCreation'
import { recordDraftKey, forgetRecordDraft } from '@/shared/composables/useRecordDraft'
import { draftKey, forgetDraft } from '@/modules/diary/draft'
import type { StudyRecordFormSubmission } from '@/modules/study/types/study-record-form'
import type { EventFormSubmission } from '@/modules/event/types/event-form'
import StudyRecordForm from '@/modules/study/components/StudyRecordForm.vue'
import { useStudyRecordCreation } from '@/modules/study/useStudyRecordCreation'
import { studyApi } from '@/modules/study/api/study.api'
import EventForm from '@/modules/event/components/EventForm.vue'
import { useEventCreation } from '@/modules/event/useEventCreation'
import { eventApi } from '@/modules/event/api/event.api'
import { ENTRY_LABELS, type EntryType } from '../types/timeline'

const props = defineProps<{ type: EntryType; date: string; dayLabel: string; recordId?: string; stageId?: string }>()
const emit = defineEmits<{ close: []; saved: [entry: { id: string; date: string; type: EntryType }]; recheck: [] }>()
const auth = useAuthStore()
const preview = usePreviewStore()
const id = props.recordId
const mode = id ? 'edit' : 'create'
const title = (id ? '编辑' : '添加') + ENTRY_LABELS[props.type]
const returnLabel = id ? '返回记录' : '返回' + props.dayLabel
const key = draftKey(String(auth.user?.id), id ? 'edit.' + id : 'new.' + props.date)
const recordKey = props.type === 'diary' ? key : recordDraftKey(String(auth.user?.id), props.type, id, props.date)
const creation = useDiaryCreation(key)
const resumed = props.type === 'diary' && !id ? creation.pending.value?.request : undefined
const studyCreation = props.type === 'study' && !id ? useStudyRecordCreation(recordKey) : null
const eventCreation = props.type === 'event' && !id ? useEventCreation(recordKey) : null
const pendingCreation = computed(() => {
  if (id) return null
  if (props.type === 'study') return studyCreation?.pending.value
  if (props.type === 'event') return eventCreation?.pending.value
  return creation.pending.value
})
const retryStored = computed(() => studyCreation?.stored.value ?? eventCreation?.stored.value ?? creation.stored.value)
const retryNotice = '保存结果待确认，可以重试上次保存。'
const { data: initial, loading, error: loadError, retry } = useResource(async () => {
  const common = { title: '', stageId: props.stageId ?? '' }
  if (props.type === 'diary') {
    const row = id ? await diaryApi.get(id) : resumed ?? { ...common, recordDate: props.date, content: '', mediaIds: [] }
    return { type: 'diary' as const, value: { ...row, stageId: row.stageId ?? '', mediaIds: row.mediaIds ?? [] } }
  }
  if (props.type === 'study') {
    const row = id ? await studyApi.get(id)
      : { ...common, studyDate: props.date, content: '', understanding: '', questions: '', noteId: '' }
    return { type: 'study' as const, value: { ...row, title: row.title ?? '', stageId: row.stageId ?? '',
      understanding: row.understanding ?? '', questions: row.questions ?? '', noteId: row.noteId ?? '' } }
  }
  const row = id ? await eventApi.get(id)
    : { ...common, eventDate: props.date, description: '', diaryId: '', mediaIds: [] }
  return { type: 'event' as const, value: { ...row, stageId: row.stageId ?? '',
    description: row.description ?? '', diaryId: row.diaryId ?? '' } }
})
const saving = ref(false)
const uploading = ref(false)
const uncertain = ref(Boolean(pendingCreation.value))
const error = ref(pendingCreation.value ? retryNotice : '')
const versionConflict = ref(false)
const edited = ref(false)
const dirty = computed(() => props.type === 'diary' ? preview.hasDraft : edited.value)
useUnsavedGuard(() => dirty.value || saving.value || uploading.value)
onBeforeUnmount(() => { if (props.type === 'diary') preview.discard() })

async function closeRecordEditor() {
  if (saving.value || uploading.value) return
  // 未读到详情时表单还未恢复，不能把暂时没有 dirty 当作放弃已有草稿。
  if (initial.value && dirty.value && !uncertain.value) {
    try {
      await ElMessageBox.confirm('放弃这次未保存的修改？', '返回当天', {
        confirmButtonText: '放弃修改', cancelButtonText: '继续写',
      })
    } catch { return }
    if (props.type === 'diary') forgetDraft(key)
    else forgetRecordDraft(recordKey)
  }
  if (uncertain.value) emit('recheck')
  emit('close')
}

async function saveRecord(date: string, write: () => Promise<{ id: string } | null>) {
  if (saving.value || uploading.value || uncertain.value) return
  saving.value = true
  error.value = ''
  const generation = auth.generation
  try {
    const saved = await write()
    if (auth.generation !== generation) return
    if (props.type === 'diary') forgetDraft(key)
    else forgetRecordDraft(recordKey)
    const savedId = id ?? saved?.id
    if (savedId) emit('saved', { id: savedId, date, type: props.type })
  } catch (cause) {
    if (isDiaryVersionConflict(cause) || (cause instanceof ApiError && cause.code === 40905)) {
      versionConflict.value = true
      return
    }
    uncertain.value = Boolean(pendingCreation.value) || (cause instanceof ApiError && cause.writeUncertain)
    if (pendingCreation.value) error.value = retryNotice
    else if (uncertain.value) error.value = '保存结果待确认，请返回核对记录。'
    else error.value = cause instanceof Error ? cause.message : '保存失败，内容已保留，可以重试。'
  } finally {
    saving.value = false
  }
}
function saveDiary(submission: DiaryFormSubmission) {
  if (submission.mode === 'edit' && id) {
    void saveRecord(submission.request.recordDate, () => diaryApi.update(id, submission.request))
  } else if (submission.mode === 'create') {
    void saveRecord(submission.request.recordDate, () => creation.create(submission.request))
  }
}
function saveStudy(submission: StudyRecordFormSubmission) {
  if (submission.mode === 'edit' && id) {
    void saveRecord(submission.request.studyDate, () => studyApi.update(id, submission.request))
  } else if (submission.mode === 'create' && studyCreation) {
    void saveRecord(submission.request.studyDate, () => studyCreation.create(submission.request))
  }
}
function saveEvent(submission: EventFormSubmission) {
  if (submission.mode === 'edit' && id) {
    void saveRecord(submission.request.eventDate, () => eventApi.update(id, submission.request))
  } else if (submission.mode === 'create' && eventCreation) {
    void saveRecord(submission.request.eventDate, () => eventCreation.create(submission.request))
  }
}
function retryCreation() {
  if (!uncertain.value || saving.value || id || !pendingCreation.value) return
  const study = studyCreation?.pending.value
  const event = eventCreation?.pending.value
  uncertain.value = false
  if (study && studyCreation) {
    void saveRecord(study.request.studyDate, () => studyCreation.create(study.request))
    return
  }
  if (event && eventCreation) {
    void saveRecord(event.request.eventDate, () => eventCreation.create(event.request))
    return
  }
  const attempt = creation.pending.value
  if (!attempt) return
  saveDiary({ mode: 'create', request: attempt.request })
}
</script>

<template>
  <ElDialog :model-value="true" class="app-scroll-dialog day-record-dialog" append-to-body align-center
    width="min(660px, calc(100vw - 24px))" :title="title"
    :before-close="closeRecordEditor" :close-on-click-modal="false">
    <template #header="{ titleId }">
      <button class="return-day" type="button" :disabled="saving || uploading" @click="closeRecordEditor">← {{ returnLabel }}</button>
      <h2 :id="titleId">{{ title }}</h2>
    </template>
    <p v-if="error" class="editor-error" role="alert">{{ error }}</p>
    <template v-if="uncertain && pendingCreation">
      <p v-if="!retryStored">本页可重试，关闭前请先核对保存结果。</p>
      <button type="button" class="quiet-button" @click="retryCreation">重试上次保存</button>
    </template>
    <ResourceState :loading="loading" :error="loadError" label="正在读取记录…" @retry="retry">
      <div v-if="initial">
        <DiaryForm v-if="initial.type === 'diary'" :initial="initial.value" :mode="mode" :draft-key="key" :locked="uncertain"
          :submitting="saving" :version-conflict="versionConflict" @reviewed-version="versionConflict = false"
          @uploading="uploading = $event" @cancel="closeRecordEditor" @submit="saveDiary" />
        <StudyRecordForm v-else-if="initial.type === 'study'" :draft-key="recordKey" :version-conflict="versionConflict" @reviewed="versionConflict = false"
          :initial="initial.value" :mode="mode" :submitting="saving" :locked="uncertain"
          @dirty="edited = $event" @cancel="closeRecordEditor"
          @submit="saveStudy" />
        <EventForm v-else :draft-key="recordKey" :version-conflict="versionConflict" @reviewed="versionConflict = false"
          :initial="initial.value" :mode="mode" :submitting="saving" :locked="uncertain"
          @uploading="uploading = $event" @dirty="edited = $event" @cancel="closeRecordEditor"
          @submit="saveEvent" />
      </div>
    </ResourceState>
  </ElDialog>
</template>

<style scoped>
.return-day { border:0; padding:4px 0; color:var(--accent-deep); background:transparent; font:var(--type-meta); }
h2 { margin-top:6px; font:var(--type-subtitle); }
:deep(.diary-form) { padding:0; border:0; background:none; box-shadow:none; }
</style>
