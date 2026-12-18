<script setup lang="ts">
import { computed, ref } from 'vue'
import { ElDialog, ElMessageBox } from 'element-plus'
import '@/styles/dialog.css'
import { useAuthStore } from '@/stores/auth'
import { ApiError } from '@/shared/api/http'
import { useUnsavedGuard } from '@/shared/composables/useUnsavedGuard'
import { useResource } from '@/shared/composables/useResource'
import ResourceState from '@/shared/components/ResourceState.vue'
import { recordDraftKey, forgetRecordDraft } from '@/shared/composables/useRecordDraft'
import type { StudyRecordFormSubmission } from '@/modules/study/types/study-record-form'
import type { EventFormSubmission } from '@/modules/event/types/event-form'
import StudyRecordForm from '@/modules/study/components/StudyRecordForm.vue'
import { useStudyRecordCreation } from '@/modules/study/useStudyRecordCreation'
import { studyApi } from '@/modules/study/api/study.api'
import EventForm from '@/modules/event/components/EventForm.vue'
import { useEventCreation } from '@/modules/event/useEventCreation'
import { eventApi } from '@/modules/event/api/event.api'
import { ENTRY_LABELS, type EntryType } from '../types/timeline'

const props = defineProps<{ type: Exclude<EntryType, 'diary'>; date: string; dayLabel: string; recordId?: string; stageId?: string }>()
const emit = defineEmits<{ close: []; saved: [entry: { id: string; date: string; type: EntryType }]; recheck: [] }>()
const auth = useAuthStore()
const id = props.recordId
const mode = id ? 'edit' : 'create'
const title = (id ? '编辑' : '添加') + ENTRY_LABELS[props.type]
const returnLabel = id ? '返回记录' : '返回' + props.dayLabel
const recordKey = recordDraftKey(String(auth.user?.id), props.type, id, props.date)
const studyCreation = props.type === 'study' && !id ? useStudyRecordCreation(recordKey) : null
const eventCreation = props.type === 'event' && !id ? useEventCreation(recordKey) : null
const pendingCreation = computed(() => {
  if (id) return null
  if (props.type === 'study') return studyCreation?.pending.value
  return eventCreation?.pending.value
})
const retryStored = computed(() => studyCreation?.stored.value ?? eventCreation?.stored.value ?? false)
const retryNotice = '保存结果待确认，可以重试上次保存。'
const { data: initial, loading, error: loadError, retry } = useResource(async () => {
  const common = { title: '', stageId: props.stageId ?? '' }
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
const dirty = ref(false)
useUnsavedGuard(() => dirty.value || saving.value || uploading.value)

async function closeRecordEditor() {
  if (saving.value || uploading.value) return
  // 未读到详情时表单还未恢复，不能把暂时没有 dirty 当作放弃已有草稿。
  if (initial.value && dirty.value && !uncertain.value) {
    try {
      await ElMessageBox.confirm('放弃这次未保存的修改？', '返回当天', {
        confirmButtonText: '放弃修改', cancelButtonText: '继续写',
      })
    } catch { return }
    forgetRecordDraft(recordKey)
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
    forgetRecordDraft(recordKey)
    const savedId = id ?? saved?.id
    if (savedId) emit('saved', { id: savedId, date, type: props.type })
  } catch (cause) {
    if ((cause instanceof ApiError && cause.code === 40905)) {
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
        <StudyRecordForm v-if="initial.type === 'study'" :draft-key="recordKey" :version-conflict="versionConflict" @reviewed="versionConflict = false"
          :initial="initial.value" :mode="mode" :submitting="saving" :locked="uncertain"
          @dirty="dirty = $event" @cancel="closeRecordEditor"
          @submit="saveStudy" />
        <EventForm v-else :draft-key="recordKey" :version-conflict="versionConflict" @reviewed="versionConflict = false"
          :initial="initial.value" :mode="mode" :submitting="saving" :locked="uncertain"
          @uploading="uploading = $event" @dirty="dirty = $event" @cancel="closeRecordEditor"
          @submit="saveEvent" />
      </div>
    </ResourceState>
  </ElDialog>
</template>

<style scoped>
.return-day { border:0; padding:4px 0; color:var(--accent-deep); background:transparent; font:var(--type-meta); }
h2 { margin-top:6px; font:var(--type-subtitle); }
</style>
