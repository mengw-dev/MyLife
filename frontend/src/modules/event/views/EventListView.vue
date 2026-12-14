<script setup lang="ts">
import { Flag } from '@element-plus/icons-vue'
import { mediaThumbnailUrl } from '@/shared/utils/media'
import { confirmRecordDeletion } from '@/shared/composables/confirmRecordDeletion'
import CatalogToolHeader from '@/shared/components/CatalogToolHeader.vue'
import RecordActions from '@/shared/components/RecordActions.vue'
import { useRoute, useRouter } from 'vue-router'
import { onMounted, ref, shallowRef } from 'vue'
import { ElButton, ElMessage } from 'element-plus'
import AppDialog from '@/shared/components/AppDialog.vue'
import CollectionEmpty from '@/shared/components/CollectionEmpty.vue'
import AppLoading from '@/shared/components/AppLoading.vue'
import { ApiError } from '@/shared/api/http'
import { useRecordDialog } from '@/shared/composables/useRecordDialog'
import { useLatestPage } from '@/shared/composables/useLatestPage'
import AppPagination from '@/shared/components/AppPagination.vue'
import { usePreviewStore } from '@/stores/preview'
import { useTimelineStore } from '@/modules/timeline/stores/timeline'
import { todayKey, validDateKey } from '@/shared/utils/date'
import EventForm from '../components/EventForm.vue'
import { eventApi } from '../api/event.api'
import type { EventFormInitialValues, EventFormSubmission } from '../types/event-form'
import type { ImportantEvent } from '@/shared/types/entities'

import { useAuthStore } from '@/stores/auth'
import { recordDraftKey, forgetRecordDraft } from '@/shared/composables/useRecordDraft'

import { useEventCreation } from '../useEventCreation'

const auth = useAuthStore()
const route = useRoute()
const router = useRouter()
const preview = usePreviewStore()
const timeline = useTimelineStore()

const { loading, failed: error, records: events, total, loadPage } = useLatestPage<ImportantEvent>()
const page = ref(1)
const pageSize = ref(10)

const dialogOpen = ref(false)
const dialogMode = ref<'create' | 'edit'>('create')
const dialogInitial = ref<EventFormInitialValues | null>(null)
const draftKey = ref('')
const submitting = ref(false)
const versionConflict = ref(false)
const creation = shallowRef<ReturnType<typeof useEventCreation>>()
const creationUncertain = ref(false)
const uploading = ref(false)

const { dirty, opening, openFailed, confirmDiscard, openLinkedRecord } = useRecordDialog(
  eventApi.get, openEdit, () => dialogOpen.value,
  () => submitting.value || uploading.value, () => creationUncertain.value,
)

function loadEventPage() {
  return loadPage(() => eventApi.list({ page: page.value, pageSize: pageSize.value }))
}

function onPageChange(payload: { page: number; pageSize: number }) {
  page.value = payload.page
  pageSize.value = payload.pageSize
  loadEventPage()
}

function openCreate(date: string = todayKey()) {
  dirty.value = false
  versionConflict.value = false
  creationUncertain.value = false
  draftKey.value = recordDraftKey(String(auth.user?.id), 'event', undefined, date)
  creation.value = useEventCreation(draftKey.value)
  creationUncertain.value = Boolean(creation.value.pending.value)
  dialogMode.value = 'create'
  dialogInitial.value = {
    title: '',
    eventDate: date,
    description: '',
    stageId: '',
    diaryId: '',
    mediaIds: [],
  }
  dialogOpen.value = true
}

function openEdit(event: ImportantEvent) {
  versionConflict.value = false
  creationUncertain.value = false
  draftKey.value = recordDraftKey(String(auth.user?.id), 'event', event.id, event.eventDate)
  dirty.value = false
  creation.value = undefined
  dialogMode.value = 'edit'
  dialogInitial.value = {
    id: event.id,
    createdAt: event.createdAt,
    version: event.version,
    title: event.title,
    eventDate: event.eventDate,
    description: event.description ?? '',
    stageId: event.stageId ?? '',
    diaryId: event.diaryId ?? '',
    mediaIds: [...event.mediaIds],
  }
  dialogOpen.value = true
}

async function closeDialog() {
  if (!await confirmDiscard()) return
  if (creationUncertain.value) {
    timeline.invalidateTimelineData()
    page.value = 1
    void loadEventPage()
  }
  if (!creationUncertain.value) forgetRecordDraft(draftKey.value)
  preview.discard()
  dialogOpen.value = false
  dialogInitial.value = null
  const back = route.query.back
  if (typeof back === 'string' && back.startsWith('/timeline/day/')) void router.push(back)
}

async function saveEventFromForm(submission: EventFormSubmission) {
  if (submitting.value || creationUncertain.value || submission.mode !== dialogMode.value) return
  submitting.value = true
  preview.markSaving()
  try {
    if (submission.mode === 'edit') {
      await eventApi.update(dialogInitial.value!.id!, submission.request)
    } else {
      await creation.value!.create(submission.request)
    }
    forgetRecordDraft(draftKey.value)
    preview.commit()
    timeline.invalidateTimelineData()
    ElMessage.success(dialogMode.value === 'edit' ? '已保存' : '已创建')
    dialogOpen.value = false
    dialogInitial.value = null
    const back = route.query.back
    if (typeof back === 'string' && /^\/(manage\/library|timeline\/day\/)[^\\\\]*$/.test(back)) {
      await router.push(back)
    } else void loadEventPage()
  } catch (cause) {
    versionConflict.value = cause instanceof ApiError && cause.code === 40905
    creationUncertain.value = dialogMode.value === 'create' && Boolean(creation.value?.pending.value)
    if (preview.draft) preview.setDraft({ ...preview.draft })
  } finally {
    submitting.value = false
  }
}

function retryCreation() {
  const attempt = creation.value?.pending.value
  if (!attempt || submitting.value) return
  creationUncertain.value = false
  void saveEventFromForm({ mode: 'create', request: attempt.request })
}

async function removeEvent(event: ImportantEvent) {
  try {
    await confirmRecordDeletion(event.title, '删除事件')
  } catch {
    return
  }
  try {
    await eventApi.remove(event.id, event.version)
    timeline.invalidateTimelineData()
    ElMessage.success('已删除')
    if (events.value.length === 1 && page.value > 1) page.value -= 1
    loadEventPage()
  } catch (cause) {
    if (cause instanceof ApiError && cause.code === 40905) void loadEventPage()
  }
}

onMounted(async () => {
  void loadEventPage()
  const createDate = route.query.createDate
  if (typeof createDate === 'string' && validDateKey(createDate)) {
    openCreate(createDate)
    return
  }
  void openLinkedRecord(route.query.edit)
})
</script>

<template>
  <div class="list-page scroll-page">
    <CatalogToolHeader title="重要事件" :count="total ? total + ' 个事件' : undefined">
      <ElButton v-if="events.length || error" type="primary" @click="openCreate()">新建事件</ElButton>
    </CatalogToolHeader>

    <div v-if="openFailed" role="alert" class="verification-notice">
      暂时无法打开要编辑的事件。
      <ElButton :disabled="opening || dialogOpen" @click="openLinkedRecord(route.query.edit)">重试打开</ElButton>
    </div>
    <AppLoading v-if="loading" text="正在加载事件…" />
    <div v-else-if="error" class="state-error" role="status">
      <p>加载失败，请稍后重试</p>
      <ElButton @click="loadEventPage">重试</ElButton>
    </div>
    <CollectionEmpty v-else-if="!events.length" illustration="flag" title="标记第一个重要时刻"
      description="一次出发，一场告别，或一个终于实现的愿望。" action="新建事件" @action="openCreate()" />
    <div v-else class="event-list scroll-content" tabindex="0" aria-label="重要事件列表">
      <article v-for="event in events" :key="event.id" class="event-card">
        <img v-if="event.mediaIds?.length" class="cover-thumb" loading="lazy" :src="mediaThumbnailUrl(event.mediaIds[0])" alt="">
        <div class="card-main">
          <p class="card-date"><Flag aria-hidden="true" />{{ event.eventDate }}{{ event.eventDate > todayKey() ? " · 计划" : "" }}</p>
          <h2 class="card-title">{{ event.title }}</h2>
          <p v-if="event.description" class="card-desc">{{ event.description }}</p>

        </div>
        <RecordActions @edit="openEdit(event)" @remove="removeEvent(event)" />
      </article>
    </div>

    <AppPagination :page="page" :page-size="pageSize" :total="total" @change="onPageChange" />

    <AppDialog :icon="Flag" :visible="dialogOpen" :busy="submitting || uploading" :title="dialogMode === 'edit' ? '编辑重要事件' : '新建重要事件'" width="620px" :before-close="closeDialog">
      <div v-if="creationUncertain" role="alert" class="verification-notice">
        <p>保存结果待确认，可以重试上次保存。</p>
        <p v-if="creation && !creation.stored.value">重试信息仅保留在本页。</p>
        <ElButton :disabled="submitting" @click="retryCreation">重试上次保存</ElButton>
        <ElButton @click="closeDialog">返回核对</ElButton>
      </div>
      <EventForm
        v-if="dialogInitial"
        :mode="dialogMode"
        :initial="dialogInitial" :draft-key="draftKey"
        :version-conflict="versionConflict" @reviewed="versionConflict = false"
        :submitting="submitting" :locked="creationUncertain"
        @submit="saveEventFromForm"
        @uploading="uploading = $event"
        @dirty="dirty = $event"
        @cancel="closeDialog"
      />
    </AppDialog>
  </div>
</template>

<style scoped>
.verification-notice { display: flex; align-items: center; gap: 12px; margin-bottom: 12px; }
.state-error {
  padding: 48px 16px;
  text-align: center;
  color: var(--muted);
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 12px;
}
.event-list {
  display: flex;
  flex-direction: column;
  gap: 12px;
  margin-top: 18px;
}
.event-card {
  display: flex;
  justify-content: space-between;
  gap: 16px;
  background: var(--surface);
  border: 1px solid var(--line);
  border-left: 4px solid var(--mark-event);
  border-radius: var(--radius);
  box-shadow: var(--shadow-card);
  padding: 16px 18px;
}
.card-title {
  font: var(--type-subtitle);
}
.card-date svg { width: 16px; }
.card-date {
  display: flex;
  align-items: center;
  gap: 6px;
  font: var(--type-meta);
  color: var(--mark-event);
  font-weight: 600;
}
.card-desc {
  margin-top: 8px;
  color: var(--ink-2);
  font-size: 13.5px;
  white-space: pre-wrap;
}
.card-actions {
  display: flex;
  flex-direction: column;
  gap: 4px;
  justify-content: center;
}
summary {cursor:pointer;text-align:center;min-width:36px;color:var(--muted)}.card-main{min-width:0;overflow-wrap:anywhere}
</style>
