<script setup lang="ts">
import { Reading } from '@element-plus/icons-vue'
import { confirmRecordDeletion } from '@/shared/composables/confirmRecordDeletion'
import type { StudyRecordFormInitialValues, StudyRecordFormSubmission } from '../types/study-record-form'
import CatalogToolHeader from '@/shared/components/CatalogToolHeader.vue'
import RecordActions from '@/shared/components/RecordActions.vue'
/**
 * 学习记录列表：分页 + 新建/编辑弹窗 + 删除确认。
 */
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
import StudyRecordForm from '../components/StudyRecordForm.vue'
import { studyApi } from '../api/study.api'
import type { StudyRecord } from '@/shared/types/entities'

import { useAuthStore } from '@/stores/auth'
import { recordDraftKey, forgetRecordDraft } from '@/shared/composables/useRecordDraft'

import { useStudyRecordCreation } from '../useStudyRecordCreation'

const auth = useAuthStore()
const route = useRoute()
const router = useRouter()
const preview = usePreviewStore()
const timeline = useTimelineStore()

const { loading, failed: error, records: list, total, loadPage } = useLatestPage<StudyRecord>()
const page = ref(1)
const pageSize = ref(10)

const dialogOpen = ref(false)
const dialogMode = ref<'create' | 'edit'>('create')
const dialogInitial = ref<StudyRecordFormInitialValues | null>(null)
const draftKey = ref('')
const submitting = ref(false)
const versionConflict = ref(false)
const creation = shallowRef<ReturnType<typeof useStudyRecordCreation>>()
const creationUncertain = ref(false)

const { dirty, opening, openFailed, confirmDiscard, openLinkedRecord } = useRecordDialog(
  studyApi.get, openEdit, () => dialogOpen.value,
  () => submitting.value, () => creationUncertain.value,
)

function loadStudyRecordPage() {
  return loadPage(() => studyApi.list({ page: page.value, pageSize: pageSize.value }))
}

function onPageChange(payload: { page: number; pageSize: number }) {
  page.value = payload.page
  pageSize.value = payload.pageSize
  loadStudyRecordPage()
}

function openCreate(date: string = todayKey()) {
  dirty.value = false
  versionConflict.value = false
  creationUncertain.value = false
  draftKey.value = recordDraftKey(String(auth.user?.id), 'study', undefined, date)
  creation.value = useStudyRecordCreation(draftKey.value)
  creationUncertain.value = Boolean(creation.value.pending.value)
  dialogMode.value = 'create'
  dialogInitial.value = {
    title: '',
    content: '',
    understanding: '',
    questions: '',
    studyDate: date,
    noteId: '',
    stageId: '',
  }
  dialogOpen.value = true
}

function openEdit(r: StudyRecord) {
  versionConflict.value = false
  creationUncertain.value = false
  draftKey.value = recordDraftKey(String(auth.user?.id), 'study', r.id, r.studyDate)
  dirty.value = false
  creation.value = undefined
  dialogMode.value = 'edit'
  dialogInitial.value = {
    id: r.id,
    createdAt: r.createdAt,
    version: r.version,
    title: r.title ?? '',
    content: r.content,
    understanding: r.understanding ?? '',
    questions: r.questions ?? '',
    studyDate: r.studyDate,
    noteId: r.noteId ?? '',
    stageId: r.stageId ?? '',
  }
  dialogOpen.value = true
}

async function closeDialog() {
  if (!await confirmDiscard()) return
  if (creationUncertain.value) {
    timeline.invalidateTimelineData()
    page.value = 1
    void loadStudyRecordPage()
  }
  if (!creationUncertain.value) forgetRecordDraft(draftKey.value)
  preview.discard()
  dialogOpen.value = false
  dialogInitial.value = null
  const back = route.query.back
  if (typeof back === 'string' && back.startsWith('/timeline/day/')) void router.push(back)
}

async function saveStudyRecordFromForm(submission: StudyRecordFormSubmission) {
  if (submitting.value || creationUncertain.value || submission.mode !== dialogMode.value) return
  submitting.value = true
  preview.markSaving()
  try {
    if (submission.mode === 'edit') {
      await studyApi.update(dialogInitial.value!.id!, submission.request)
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
    } else void loadStudyRecordPage()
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
  void saveStudyRecordFromForm({ mode: 'create', request: attempt.request })
}

async function removeRecord(r: StudyRecord) {
  try {
    await confirmRecordDeletion(r.title || '学习记录', '删除学习记录')
  } catch {
    return
  }
  try {
    await studyApi.remove(r.id, r.version)
    timeline.invalidateTimelineData()
    ElMessage.success('已删除')
    if (list.value.length === 1 && page.value > 1) page.value -= 1
    loadStudyRecordPage()
  } catch (cause) {
    if (cause instanceof ApiError && cause.code === 40905) void loadStudyRecordPage()
  }
}

onMounted(async () => {
  void loadStudyRecordPage()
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
    <CatalogToolHeader title="学习记录" :count="total ? total + ' 条记录' : undefined">
      <ElButton v-if="list.length || error" type="primary" @click="openCreate()">新建学习记录</ElButton>
    </CatalogToolHeader>

    <div v-if="openFailed" role="alert" class="verification-notice">
      暂时无法打开要编辑的学习记录。
      <ElButton :disabled="opening || dialogOpen" @click="openLinkedRecord(route.query.edit)">重试打开</ElButton>
    </div>
    <AppLoading v-if="loading" text="正在加载学习记录…" />
    <div v-else-if="error" class="state-error" role="status">
      <p>加载失败，请稍后重试</p>
      <ElButton @click="loadStudyRecordPage">重试</ElButton>
    </div>
    <CollectionEmpty v-else-if="!list.length" title="今天学到了什么？"
      description="从一个刚刚弄懂的知识点写起。" action="新建学习记录" @action="openCreate()" />
    <div v-else class="record-list scroll-content" tabindex="0" aria-label="学习记录列表">
      <article v-for="r in list" :key="r.id" class="record-card">
        <div class="card-main">
          <p class="card-meta">
            <span class="date"><Reading aria-hidden="true" />{{ r.studyDate }}</span>
            <span v-if="r.noteTitleSnapshot" class="note">{{ r.noteTitleSnapshot }}</span>
          </p>
          <h2 class="card-title">{{ r.title || '学习记录' }}</h2>
          <p class="card-excerpt">{{ r.content }}</p>
          <p v-if="r.understanding" class="understanding">我的理解　{{ r.understanding }}</p>

        </div>
        <RecordActions @edit="openEdit(r)" @remove="removeRecord(r)" />
      </article>
    </div>

    <AppPagination :page="page" :page-size="pageSize" :total="total" @change="onPageChange" />

    <AppDialog :icon="Reading" :visible="dialogOpen" :busy="submitting" :title="dialogMode === 'edit' ? '编辑学习记录' : '新建学习记录'" width="620px" :before-close="closeDialog">
      <div v-if="creationUncertain" role="alert" class="verification-notice">
        <p>保存结果待确认，可以重试上次保存。</p>
        <p v-if="creation && !creation.stored.value">重试信息仅保留在本页。</p>
        <ElButton :disabled="submitting" @click="retryCreation">重试上次保存</ElButton>
        <ElButton @click="closeDialog">返回核对</ElButton>
      </div>
      <StudyRecordForm
        v-if="dialogInitial"
        :mode="dialogMode"
        :initial="dialogInitial" :draft-key="draftKey"
        :version-conflict="versionConflict" @reviewed="versionConflict = false"
        :submitting="submitting" :locked="creationUncertain"
        @submit="saveStudyRecordFromForm"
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
.record-list {
  display: flex;
  flex-direction: column;
  gap: 12px;
  margin-top: 18px;
}
.record-card {
  display: flex;
  justify-content: space-between;
  gap: 16px;
  background: var(--surface);
  border: 1px solid var(--line);
  border-left: 3px solid var(--mark-study);
  border-radius: var(--radius);
  box-shadow: var(--shadow-panel);
  padding: 16px 18px;
}
.card-title {
  font-size: 15px;
}
.card-meta {
  display: flex;
  gap: 12px;
  font: var(--type-meta);
  color: var(--muted);
}
.card-meta .date svg { width: 16px; color: var(--mark-study); }
.card-meta .date {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  font-family: var(--font-serif);
  color: var(--mark-study);
}
.card-excerpt {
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
.understanding { border-left:2px solid var(--mark-study); padding-left:10px; margin-top:8px; font:var(--type-meta); color:var(--mark-study); max-width:100%; overflow:hidden; display:-webkit-box; -webkit-box-orient:vertical; -webkit-line-clamp:1; }
@media(max-width:580px) {
  .card-meta { flex-wrap:wrap; gap:4px 12px; }
  .understanding { -webkit-line-clamp:2; }
}
</style>
