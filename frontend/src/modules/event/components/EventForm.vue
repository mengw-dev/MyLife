<script setup lang="ts">
import { reactive, ref } from 'vue'
import { validDateKey } from '@/shared/utils/date'
import LifeStageSelect from '@/modules/life-stage/components/LifeStageSelect.vue'
import RelatedRecordSelect from '@/modules/library/RelatedRecordSelect.vue'
import AttachmentPicker from '@/shared/components/AttachmentPicker.vue'
import type { EventSaveRequest } from '../api/event.api'
import type { EventFormInitialValues } from '../types/event-form'

import { useRecordDraft } from '@/shared/composables/useRecordDraft'

const props = defineProps<{
  draftKey: string; mode: 'create' | 'edit'
  initial: EventFormInitialValues | null
  submitting?: boolean
  locked?: boolean
}>()
const emit = defineEmits<{
  submit: [request: EventSaveRequest]
  cancel: []
  associationChanged: []
  uploading: [busy: boolean]
  mediaChanged: []
}>()
const form = reactive({
  title: props.initial?.title ?? '',
  description: props.initial?.description ?? '',
  eventDate: props.initial?.eventDate ?? '',
  mediaIds: [...(props.initial?.mediaIds ?? [])],
  stageId: props.initial?.stageId ?? '',
  diaryId: props.initial?.diaryId ?? '',
})
const draftNotice = useRecordDraft(props.draftKey, form)
const error = ref('')
const uploading = ref(false)

function submitEvent() {
  if (props.submitting || props.locked || uploading.value) return
  error.value = ''
  if (!form.title.trim() || !validDateKey(form.eventDate)) {
    error.value = '请填写事件标题和有效日期。'
    return
  }
  emit('submit', {
    title: form.title.trim(),
    description: form.description.trim() || null,
    eventDate: form.eventDate,
    mediaIds: [...form.mediaIds],
    stageId: form.stageId || null,
    diaryId: form.diaryId || null,
  })
}
</script>

<template>
  <form class="editor-fields" @submit.prevent="submitEvent">
    <fieldset :disabled="submitting || locked">
      <label>事件日期<input v-model="form.eventDate" type="date" min="1000-01-01" max="9999-12-31" required></label>
      <label>事件标题<input v-model="form.title" maxlength="200" required placeholder="一件值得记住的事"></label>
      <label>描述<textarea v-model="form.description" maxlength="100000" rows="4" placeholder="补充一些细节"></textarea></label>
      <div><span class="field-label">照片</span><AttachmentPicker v-model="form.mediaIds" :disabled="submitting || locked"
        @update:model-value="emit('mediaChanged')" @uploading="busy => { uploading = busy; emit('uploading', busy) }" /></div>
      <LifeStageSelect v-model="form.stageId" :disabled="submitting || locked" />
      <RelatedRecordSelect v-model="form.diaryId" kind="diary" :disabled="submitting || locked"
        @update:model-value="emit('associationChanged')" />
    </fieldset>
    <p v-if="draftNotice" role="status">{{ draftNotice }}</p>
    <p v-if="error" class="editor-error" role="alert">{{ error }}</p>
    <div class="editor-actions">
      <button type="button" class="quiet-button" :disabled="submitting || locked || uploading" @click="$emit('cancel')">取消</button>
      <button type="submit" class="primary-link" :disabled="submitting || locked || uploading">{{ locked ? '结果待确认' : submitting ? '正在保存…' : mode === 'create' ? '新增事件' : '保存事件' }}</button>
    </div>
  </form>
</template>
