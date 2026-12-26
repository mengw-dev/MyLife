<script setup lang="ts">
import type { DiaryFormInitialValues, DiaryFormSubmission } from '../types/diary-form'
import { openDiaryPreviewKey } from '@/modules/timeline/composables/editorPreview'
import { computed, inject, onBeforeUnmount, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ApiError } from '@/shared/api/http'
import DraftTextRecovery from '@/shared/components/DraftTextRecovery.vue'
import ResourceState from '@/shared/components/ResourceState.vue'
import { PATHS } from '@/shared/constants/paths'
import { listOrigin } from '@/shared/composables/useListVisit'
import { useResource } from '@/shared/composables/useResource'
import { useUnsavedGuard } from '@/shared/composables/useUnsavedGuard'
import { useAuthStore } from '@/stores/auth'
import { usePreviewStore } from '@/stores/preview'
import { useTimelineStore } from '@/modules/timeline/stores/timeline'
import { fetchDayDetail } from '@/modules/timeline/api/timeline.api'
import { todayKey, validDateKey } from '@/shared/utils/date'
import { ElMessage, ElMessageBox } from 'element-plus'
import { draftKey, forgetDraft, keepDraft, readDraft, type WrittenFields } from '../draft'
import { useDiaryCreation } from '../useDiaryCreation'
import DiarySavedMark from '../components/DiarySavedMark.vue'
import DiaryForm from '../components/DiaryForm.vue'
import { diaryApi, isDiaryVersionConflict, type DiarySaveRequest } from '../api/diary.api'
import { isCloudDraftConflict, type DiaryDraftFields } from '../api/diaryDraft.api'
import { useCloudDiaryDraft } from '../useCloudDiaryDraft'

const props = defineProps<{ inlineId?: string; spread?: boolean }>()
const emit = defineEmits<{ ready: []; close: []; saved: [entry: { type: 'diary'; id: string; date: string }] }>()
const route = useRoute()
const openPreview = inject(openDiaryPreviewKey, undefined)
const router = useRouter()
const auth = useAuthStore()
const preview = usePreviewStore()
const sessionGeneration = auth.generation
let active = true
const isCurrent = () => active && auth.generation === sessionGeneration
const timeline = useTimelineStore()
const isEdit = !!props.inlineId || route.params.id != null
const id = String(props.inlineId ?? route.params.id ?? '')
const cloudKey = isEdit ? 'edit.' + id : 'new.' + route.query.draft
function localDraftKey() {
  const user = String(auth.user?.id)
  const date = route.query.recordDate
  // 旧版当天弹窗以日期标识未发布的草稿，重试时保留原创建凭证。
  if (!isEdit && typeof date === 'string' && validDateKey(date)) {
    const legacy = draftKey(user, 'new.' + date)
    try {
      if (sessionStorage.getItem(legacy) || sessionStorage.getItem(legacy + ':pending-create')) return legacy
    } catch { /* 浏览器存储不可用，沿用本次编辑标识。 */ }
  }
  return draftKey(user, cloudKey)
}
const key = localDraftKey()
const cloud = useCloudDiaryDraft(cloudKey, key)
const creation = useDiaryCreation(key, () => cloud.publishRevision.value,
  !isEdit && cloud.enabled ? cloudKey.slice(4) : undefined)
const resumed = !isEdit ? creation.pending.value?.request : undefined
const retryNotice = '保存结果待确认，可以重试上次保存。'
const savedId = ref(id)
const editorVersion = ref(0)
const restoredCloud = ref<WrittenFields>()
const cloudAction = ref(false)
const cloudMessage = ref('')
const back = typeof route.query.back === 'string' && /^\/(?:timeline\/day\/\d{4}-\d{2}-\d{2}(?:\/diary\/\d+)?|search|manage\/diary-drafts)(?:\?|$)/.test(route.query.back) ? route.query.back : ''
function backToReading(date: string) {
  const path = PATHS.timelineDay(date)
  if (!back) return fromList || returnToCatalog()
  const target = router.resolve(back)
  if (target.name === 'search' || target.name === 'diary-drafts') return back
  const query = target.query
  const outside = (typeof query.types === 'string' && !query.types.split(',').includes('diary'))
    || (query.stageId && query.stageId !== submitted.value?.stageId)
  return { path, query: { ...query, focusType: 'diary', focusId: savedId.value,
    temporary: outside ? '1' : query.temporary, resumeDate: outside ? target.params.date : query.resumeDate } }
}
const fromList = !back && isEdit ? listOrigin(route.query.fromList, PATHS.diaries) : undefined
function returnToCatalog() {
  const query = { ...route.query, draft: undefined, back: undefined, fromList: undefined, recordDate: undefined }
  if (state.value !== 'saved' && state.value !== 'saved-stale') return { name: 'library', query }
  return { name: 'library', query: {
    ...query, focusDate: submitted.value?.recordDate, cursor: undefined, item: 'diary-' + savedId.value,
  } }
}
function leaveEditor() {
  const target = back || fromList || returnToCatalog()
  const previous = window.history.state?.back
  if (previous === router.resolve(target).fullPath) return router.back()
  // 从目录进入时编辑器会补上当前条目和视图，取消要回到点击前的原始列表。
  if (!back && !fromList && typeof previous === 'string' && /^\/manage\/library(?:\?|$)/.test(previous)) {
    const origin = router.resolve(previous)
    if (['types', 'q', 'from', 'to', 'stageId', 'chapter', 'page'].every(k => origin.query[k] === route.query[k])) {
      return router.back()
    }
  }
  return router.replace(target)
}
const cancelling = ref(false)
const uploading = ref(false)
const editorBusy = computed(() => cancelling.value || cloudAction.value || state.value === 'saving')
async function cancel() {
  if (editorBusy.value || uploading.value) return
  if (loading.value || error.value || state.value === 'saved' || state.value === 'saved-stale') {
    if (props.inlineId) return emit('close')
    await leaveEditor()
    return
  }
  if (preview.hasDraft || creation.pending.value) {
    const prompt = creation.pending.value ? '上次保存可能已成功。放弃重试并离开？' : '放弃这次未保存的修改？'
    try {
      await ElMessageBox.confirm(prompt, '取消编辑', {
        confirmButtonText: creation.pending.value ? '放弃重试' : '放弃修改',
        cancelButtonText: '留在本页',
      })
    } catch { return }
  }
  if (!isCurrent() || editorBusy.value || uploading.value) return
  cancelling.value = true
  try {
    await cloud.discard()
    if (!isCurrent()) return
    creation.discard()
    forgetDraft(key)
    preview.discard()
    if (props.inlineId) return emit('close')
    const failure = await leaveEditor()
    if (failure) cloud.resume()
  } catch (cause) {
    message.value = cause instanceof Error ? cause.message : '暂时无法删除云草稿，请重试。'
    cloud.resume()
  } finally {
    cancelling.value = false
  }
}
const state = ref<'idle' | 'saving' | 'uncertain' | 'saved' | 'saved-stale'>(resumed ? 'uncertain' : 'idle')
const message = ref(resumed ? retryNotice : '')
const submitted = ref<DiarySaveRequest | undefined>(resumed)
const checking = ref(false)
const recoverableDraft = ref<WrittenFields>()
const versionConflict = ref(false)
const locked = computed(() => ['uncertain', 'saved', 'saved-stale'].includes(state.value))
const cloudStatus = computed(() => {
  if (cloud.status.value === 'waiting' || cloud.status.value === 'syncing') return '正在同步云草稿…'
  if (cloud.status.value === 'saved') return '云草稿已同步，可换设备继续。'
  if (cloud.status.value === 'local') return '云端暂未同步，输入仍留在此编辑页。'
  if (cloud.status.value === 'conflict') return '云端草稿已变化。请先核对，也可以把当前输入另存一份。'
  return ''
})

function retainCloudFields(fields: DiaryDraftFields) {
  restoredCloud.value = { ...fields, stageId: fields.stageId ?? '', expectedVersion: fields.baseVersion }
  keepDraft(key, restoredCloud.value)
}

const { data: initial, loading, error, retry } = useResource<DiaryFormInitialValues>(async () => {
  const local = readDraft(key)
  restoredCloud.value = undefined
  recoverableDraft.value = local
  if (!resumed) {
    const fields = await cloud.initialize(local ? {
      ...local, stageId: local.stageId || null, baseVersion: local.expectedVersion ?? null,
    } : undefined)
    if (!isCurrent()) throw new Error('编辑页已切换')
    if (fields) retainCloudFields(fields)
  }
  if (isEdit) {
    const diary = await diaryApi.get(id)
    return { ...diary, stageId: diary.stageId ?? '', mediaIds: [...diary.mediaIds] }
  }
  if (resumed) return { ...resumed, stageId: resumed.stageId ?? '', mediaIds: resumed.mediaIds ?? [] }
  const from = route.query.recordDate
  const stage = route.query.stageId
  return { title: '', content: '', recordDate: typeof from === 'string' && validDateKey(from) ? from : todayKey(),
    stageId: typeof stage === 'string' && /^[1-9]\d{0,18}$/.test(stage) ? stage : '', mediaIds: [] }
})

// 读取草稿和原文时保留书页，避免正文先缩成一行加载提示。
watch(loading, busy => { if (props.inlineId && !busy) emit('ready') })

useUnsavedGuard(() => auth.isLoggedIn && (
  state.value === 'saving' || uploading.value || cloud.pendingClear.value
  || (preview.hasDraft && !cloud.safelySynced.value)
), undefined, cloud.settleClear)
onBeforeUnmount(() => {
  active = false
  preview.discard()
})

async function refreshSavedDiaryDay() {
  if (!submitted.value || checking.value) return
  checking.value = true
  try {
    await fetchDayDetail(submitted.value.recordDate, { types: 'diary', pageSize: 1 })
    state.value = 'saved'
    message.value = '日记已保存，可以在时间线中翻到这一天。'
    return true
  } catch {
    state.value = 'saved-stale'
    message.value = '日记已保存，时间线暂时未能刷新。可以单独重试读取。'
  } finally {
    checking.value = false
  }
}

async function saveDiary(submission: DiaryFormSubmission) {
  const { request } = submission
  if (state.value !== 'idle' || editorBusy.value || !isCurrent()) return
  state.value = 'saving'
  message.value = ''
  submitted.value = request
  preview.markSaving()
  try {
    await cloud.pause()
    if (!isCurrent()) return
    if (cloud.status.value === 'conflict') {
      state.value = 'idle'
      preview.saving = false
      cloud.resume()
      return
    }
    if (submission.mode === 'edit') await diaryApi.update(id, submission.request, cloud.publishRevision.value)
    else savedId.value = (await creation.create(request)).id
  } catch (cause) {
    if (!isCurrent()) return
    preview.saving = false
    if (isCloudDraftConflict(cause)) {
      state.value = 'idle'
      await cloud.publishConflict()
    } else if (isDiaryVersionConflict(cause)) {
      state.value = 'idle'
      versionConflict.value = true
    } else if (creation.pending.value || (cause instanceof ApiError && cause.writeUncertain)) {
      state.value = 'uncertain'
      message.value = creation.pending.value ? retryNotice : '修改结果待确认。请按原日记核对已保存版本，再决定是否继续编辑。'
    } else {
      state.value = 'idle'
      message.value = cause instanceof Error ? cause.message : '保存失败，草稿已保留。'
    }
    if (state.value === 'idle') cloud.resume()
    return
  }
  if (!isCurrent()) return
  forgetDraft(key)
  preview.commit()
  if (props.inlineId) {
    state.value = 'saved'
    emit('saved', { type: 'diary', id, date: request.recordDate })
    return
  }
  timeline.invalidateTimelineData()
  if (await refreshSavedDiaryDay() && isCurrent()) {
    ElMessage.success('日记已保存')
    await router.replace(backToReading(request.recordDate))
  }
}

async function resolveCloudDraft(choice: 'copy' | 'remote') {
  if (editorBusy.value || uploading.value) return
  cloudAction.value = true
  cloudMessage.value = ''
  try {
    if (choice === 'copy') {
      if (await cloud.saveCopy()) cloudMessage.value = '已另存为新草稿，可以从云草稿列表打开。'
      return
    }
    try {
      await ElMessageBox.confirm('使用云端内容会替换当前表单中的输入。', '使用云端草稿', {
        confirmButtonText: '使用云端内容', cancelButtonText: '继续查看',
      })
    } catch { return }
    const fields = await cloud.chooseRemote()
    if (!isCurrent()) return
    // 采用远端后，不能让下一次保存重放旧版待确认的请求。
    creation.discard()
    submitted.value = undefined
    restoredCloud.value = undefined
    forgetDraft(key)
    if (fields) retainCloudFields(fields)
    editorVersion.value++
  } catch (cause) {
    cloudMessage.value = cause instanceof Error ? cause.message : '云草稿操作失败，请重试。'
  } finally {
    cloudAction.value = false
  }
}
function checkUncertainUpdate() {
  if (!isEdit || state.value !== 'uncertain') return
  // 改期请求可能根本没有写入。按原 ID 核对，在用户确认前不重发写请求。
  versionConflict.value = true
  state.value = 'idle'
  message.value = ''
}

function finishVersionReview() {
  versionConflict.value = false
  cloud.resume()
}

function retryCreation() {
  const attempt = creation.pending.value
  if (state.value !== 'uncertain' || !attempt) return
  state.value = 'idle'
  void saveDiary({ mode: 'create', request: attempt.request })
}
</script>

<template>
  <section :data-opening="(inlineId && loading) || undefined" :class="inlineId ? 'inline-editor' : 'editor-page scroll-page'">
    <div v-if="!inlineId || error || loading" class="editor-nav">
      <button type="button" class="back-link quiet-button" :disabled="editorBusy || uploading" @click="cancel">
        {{ inlineId ? '← 返回当天' : back.startsWith('/search') ? '← 返回搜索结果' : back === '/manage/diary-drafts' ? '← 返回云草稿' : back ? '← 返回当天' : savedId && !fromList && route.query.view === 'split' ? '← 返回阅读' : '← 返回记录库' }}
      </button>
      <slot name="tools" />
      <button v-if="initial && state !== 'saved' && openPreview" type="button" class="preview-link quiet-button" @click="openPreview()">年鉴预览</button>
    </div>

    <h1 class="editor-title">{{ isEdit ? '编辑日记' : '写下一天' }}</h1>
    <DraftTextRecovery v-if="isEdit && error" :local="recoverableDraft" :remote="cloud.remote.value || undefined" />
    <ResourceState :loading="loading" :error="error" label="正在读取日记…" @retry="retry">
      <div v-if="message" class="save-notice" :data-state="state" role="status">
        <DiarySavedMark
          v-if="state === 'saved' && submitted"
          :date="submitted.recordDate"
          :cover-id="submitted.mediaIds?.[0]"
        />
        <p>{{ message }}</p>
        <p v-if="state === 'uncertain' && creation.pending.value && !creation.stored.value">本页可重试，关闭前请先核对保存结果。</p>
        <button v-if="state === 'uncertain' && creation.pending.value" type="button" class="quiet-button" @click="retryCreation">重试上次保存</button>
        <button v-if="state === 'uncertain' && isEdit" type="button" class="quiet-button" @click="checkUncertainUpdate">核对原日记</button>
        <div v-if="submitted && locked" class="notice-actions">
          <button v-if="state === 'saved-stale'" type="button" class="quiet-button" :disabled="checking" @click="refreshSavedDiaryDay">刷新时间线</button>
          <RouterLink class="quiet-button" :to="'/timeline/day/' + submitted.recordDate">{{ state === 'uncertain' ? '核对当日记录' : '查看这一天' }}</RouterLink>
          <RouterLink v-if="state !== 'uncertain'" class="quiet-button" :to="{path:'/timeline',query:{center:submitted.recordDate,scale:'55'}}">在年鉴中查看</RouterLink>
          <RouterLink v-if="state !== 'uncertain'" class="primary-link" :to="backToReading(submitted.recordDate)">返回阅读</RouterLink>
        </div>
      </div>
      <div v-if="cloudStatus && state === 'idle'" class="cloud-notice">
        <p role="status">{{ cloudStatus }}</p>
        <button v-if="cloud.status.value === 'local'" type="button" class="quiet-button" @click="cloud.retry">重试同步</button>
        <template v-if="cloud.status.value === 'conflict'">
          <details v-if="cloud.remote.value">
            <summary>查看云端内容</summary>
            <strong>{{ cloud.remote.value.title }}</strong>
            <p class="cloud-excerpt">{{ cloud.remote.value.content }}</p>
          </details>
          <button v-if="preview.hasDraft" type="button" class="quiet-button" :disabled="cloudAction" @click="resolveCloudDraft('copy')">另存当前输入为草稿</button>
          <button type="button" class="quiet-button" :disabled="cloudAction" @click="resolveCloudDraft('remote')">使用云端内容</button>
        </template>
        <p v-if="cloudMessage" role="status">{{ cloudMessage }}</p>
      </div>
      <DiaryForm :inline="!!inlineId" :spread="spread" :class="{ 'scroll-content': !inlineId }" v-if="initial && state !== 'saved'" :key="editorVersion" :draft-key="key" :initial="initial" :mode="isEdit ? 'edit' : 'create'"
        :submitting="state === 'saving'" :locked="locked || cancelling || cloudAction" :uncertain="state === 'uncertain'" :version-conflict="versionConflict"
        :cloud-conflict="cloud.status.value === 'conflict'" :restored-cloud="restoredCloud" @uploading="uploading = $event" @draft-changed="cloud.setFields"
        @reviewed-version="finishVersionReview" @submit="saveDiary" @cancel="cancel" />
    </ResourceState>
  </section>
</template>

<style scoped>
.inline-editor { display:flex; flex-direction:column; min-width:0; padding:18px 0 30px; }
.inline-editor[data-opening] { position:absolute; inset:0 0 auto auto; z-index:2; background:var(--surface); border-radius:10px;
  animation:show-loading .1s .3s backwards;
}
@keyframes show-loading { from { opacity:0; } to { opacity:1; } }
@media(min-width:900px) {
  .inline-editor { padding:10px 0 12px; }
}
.inline-editor :deep(.diary-form) { padding:0; border:none; box-shadow:none; background:none; }
.editor-page { max-width:860px; margin:0 auto; padding-top:0; }
.editor-title { position:absolute; width:1px; height:1px; overflow:hidden; clip-path:inset(50%); }
.back-link { background:none; border:0; padding-inline:0; align-self:flex-start; margin-bottom:12px; color:var(--accent-deep); }
.save-notice { padding: 12px 15px; margin-bottom: 12px; background: var(--accent-soft); border: 1px solid var(--line-strong); border-radius: var(--radius); }
.save-notice[data-state="uncertain"], .save-notice[data-state="idle"] { color: var(--warning); background: var(--surface); }
.notice-actions { display: flex; gap: 8px; flex-wrap: wrap; margin-top: 8px; }
.save-notice[data-state="saved"] {
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 10px;
  margin: clamp(8px, 5vh, 48px) auto;
  padding: clamp(20px, 5vw, 48px) 16px;
  width: min(100%, 620px);
  text-align: center;
  background: var(--surface);
  border-color: var(--line);
  box-shadow: var(--shadow-card);
}
.save-notice[data-state="saved"] p { margin: 0; text-wrap: balance; }
.save-notice[data-state="saved"] .notice-actions { justify-content: center; }
.cloud-notice { margin-bottom:10px; color:var(--muted); font:var(--type-meta); }
.cloud-notice p { margin-block:4px; }
.cloud-excerpt { max-height:180px; overflow:auto; white-space:pre-wrap; overflow-wrap:anywhere; }
.editor-nav {
  display:flex; align-items:center; gap:8px; min-height:var(--editor-tools,56px); padding-bottom:10px;
}
.editor-nav .back-link { margin:0 auto 0 0; align-self:center; }
.preview-link { display:none; }
@media(max-width:1199px) {
  .preview-link { display:block; }
}
@media(max-width:720px) {
  .editor-nav { justify-content:space-between; flex-wrap:wrap; gap:4px; }
  .editor-nav .back-link { margin:0; }
  .editor-nav button { min-height:44px; white-space:normal; }
  .editor-page :deep(textarea) { scroll-margin-bottom:104px; }
}
</style>
