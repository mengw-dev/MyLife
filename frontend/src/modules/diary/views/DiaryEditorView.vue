<script setup lang="ts">
import type { DiaryFormInitialValues, DiaryFormSubmission } from '../types/diary-form'
import { computed, onBeforeUnmount, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ApiError } from '@/shared/api/http'
import ResourceState from '@/shared/components/ResourceState.vue'
import { useResource } from '@/shared/composables/useResource'
import { useUnsavedGuard } from '@/shared/composables/useUnsavedGuard'
import { useAuthStore } from '@/stores/auth'
import { usePreviewStore } from '@/stores/preview'
import { useTimelineStore } from '@/modules/timeline/stores/timeline'
import { fetchDayDetail } from '@/modules/timeline/api/timeline.api'
import { todayKey, validDateKey } from '@/shared/utils/date'
import { ElMessageBox } from 'element-plus'
import { draftKey, forgetDraft } from '../draft'
import { useDiaryCreation } from '../useDiaryCreation'
import DiaryForm from '../components/DiaryForm.vue'
import { diaryApi, isDiaryVersionConflict, type DiarySaveRequest } from '../api/diary.api'

const route = useRoute()
const router = useRouter()
const auth = useAuthStore()
const preview = usePreviewStore()
const timeline = useTimelineStore()
const isEdit = route.params.id != null
const id = String(route.params.id ?? '')
const key = draftKey(String(auth.user?.id), isEdit ? 'edit.' + id : 'new.' + route.query.draft)
const creation = useDiaryCreation(key)
const resumed = !isEdit ? creation.pending.value?.request : undefined
const retryNotice = '保存结果待确认，可以重试上次保存。'
const savedId = ref(id)
const back = typeof route.query.back === 'string' && /^\/timeline\/day\//.test(route.query.back) ? route.query.back : ''
const returnToCatalog = () => ({name:'library',query:{...route.query, draft:undefined, back:undefined,
  focusDate:submitted.value?.recordDate, item:savedId.value ? 'diary-'+savedId.value : route.query.item}})
async function cancel() {
  if (preview.hasDraft || creation.pending.value) {
    const prompt = creation.pending.value ? '上次保存可能已成功。放弃重试并离开？' : '放弃这次未保存的修改？'
    try {
      await ElMessageBox.confirm(prompt, '取消编辑', {
        confirmButtonText: creation.pending.value ? '放弃重试' : '放弃修改',
        cancelButtonText: '留在本页',
      })
    } catch { return }
  }
  creation.discard()
  forgetDraft(key)
  preview.discard()
  await router.push(back || returnToCatalog())
}
const state = ref<'idle' | 'saving' | 'uncertain' | 'saved' | 'saved-stale'>(resumed ? 'uncertain' : 'idle')
const message = ref(resumed ? retryNotice : '')
const submitted = ref<DiarySaveRequest | undefined>(resumed)
const checking = ref(false)
const versionConflict = ref(false)
const locked = computed(() => ['uncertain', 'saved', 'saved-stale'].includes(state.value))
const { data: initial, loading, error, retry } = useResource<DiaryFormInitialValues>(async () => {
  if (isEdit) {
    const diary = await diaryApi.get(id)
    return { ...diary, stageId: diary.stageId ?? '', mediaIds: [...diary.mediaIds] }
  }
  if (resumed) return { ...resumed, stageId: resumed.stageId ?? '', mediaIds: resumed.mediaIds ?? [] }
  const from = route.query.recordDate
  return { title: '', content: '', recordDate: typeof from === 'string' && validDateKey(from) ? from : todayKey(),
    stageId: '', mediaIds: [] }
})

useUnsavedGuard(() => auth.isLoggedIn && preview.hasDraft)
onBeforeUnmount(() => preview.discard())

async function refreshSavedDiaryDay() {
  if (!submitted.value || checking.value) return
  checking.value = true
  try {
    await fetchDayDetail(submitted.value.recordDate, { types: 'diary', pageSize: 1 })
    state.value = 'saved'
    message.value = '日记已保存，可以在时间线中翻到这一天。'
  } catch {
    state.value = 'saved-stale'
    message.value = '日记已保存，时间线暂时未能刷新。可以单独重试读取。'
  } finally {
    checking.value = false
  }
}

async function saveDiary(submission: DiaryFormSubmission) {
  const { request } = submission
  if (state.value !== 'idle') return
  const generation = auth.generation
  state.value = 'saving'
  message.value = ''
  submitted.value = request
  preview.markSaving()
  try {
    if (submission.mode === 'edit') await diaryApi.update(id, submission.request)
    else savedId.value = (await creation.create(request)).id
  } catch (cause) {
    if (auth.generation !== generation) return
    preview.saving = false
    if (isDiaryVersionConflict(cause)) {
      state.value = 'idle'
      versionConflict.value = true
    } else if (creation.pending.value || (cause instanceof ApiError && cause.writeUncertain)) {
      state.value = 'uncertain'
      message.value = creation.pending.value ? retryNotice : '修改结果待确认，请先核对当日记录。'
    } else {
      state.value = 'idle'
      message.value = cause instanceof Error ? cause.message : '保存失败，草稿已保留。'
    }
    return
  }
  if (auth.generation !== generation) return
  forgetDraft(key)
  preview.commit()
  timeline.invalidateTimelineData()
  await refreshSavedDiaryDay()
}
function retryCreation() {
  const attempt = creation.pending.value
  if (state.value !== 'uncertain' || !attempt) return
  state.value = 'idle'
  void saveDiary({ mode: 'create', request: attempt.request })
}
</script>

<template>
  <section class="editor-page scroll-page">
    <button type="button" class="back-link quiet-button" :disabled="state === 'saving'" @click="cancel">{{ back || savedId || route.query.item ? "← 返回阅读" : "← 返回记录目录" }}</button>

    <p class="folio-kicker">WRITE IT DOWN</p>
    <h1 class="folio-title">{{ isEdit ? '编辑日记' : '写下一天' }}</h1>
    <ResourceState :loading="loading" :error="error" label="正在读取日记…" @retry="retry">
      <div v-if="message" class="save-notice" :data-state="state" role="status">
        <p>{{ message }}</p>
        <p v-if="state === 'uncertain' && creation.pending.value && !creation.stored.value">本页可重试，关闭前请先核对保存结果。</p>
        <button v-if="state === 'uncertain' && creation.pending.value" type="button" class="quiet-button" @click="retryCreation">重试上次保存</button>
        <div v-if="submitted && locked" class="notice-actions">
          <button v-if="state === 'saved-stale'" type="button" class="quiet-button" :disabled="checking" @click="refreshSavedDiaryDay">刷新时间线</button>
          <RouterLink class="quiet-button" :to="'/timeline/day/' + submitted.recordDate">{{ state === 'uncertain' ? '核对当日记录' : '查看这一天' }}</RouterLink>
          <RouterLink v-if="state !== 'uncertain'" class="quiet-button" :to="{path:'/timeline',query:{center:submitted.recordDate,scale:'55'}}">在年鉴中查看</RouterLink>
          <RouterLink v-if="state !== 'uncertain'" class="primary-link" :to="back ? {path:'/timeline/day/'+submitted.recordDate+'/diary/'+savedId,query:router.resolve(back).query} : returnToCatalog()">返回阅读</RouterLink>
        </div>
      </div>
      <DiaryForm class="scroll-content" v-if="initial && state !== 'saved'" :draft-key="key"  :initial="initial" :mode="isEdit ? 'edit' : 'create'"
        :submitting="state === 'saving'" :locked="locked" :version-conflict="versionConflict"
        @reviewed-version="versionConflict = false" @submit="saveDiary" @cancel="cancel" />
    </ResourceState>
  </section>
</template>

<style scoped>
.editor-page { max-width: 800px; margin: auto; }
.back-link { align-self:flex-start; margin-bottom:12px; color:var(--accent-deep); }
.save-notice { padding: 12px 15px; margin-bottom: 12px; background: var(--accent-soft); border: 1px solid var(--line-strong); border-radius: var(--radius); }
.save-notice[data-state="uncertain"], .save-notice[data-state="idle"] { color: var(--warning); background: var(--surface); }
.notice-actions { display: flex; gap: 8px; flex-wrap: wrap; margin-top: 8px; }
</style>
