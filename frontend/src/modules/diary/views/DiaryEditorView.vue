<script setup lang="ts">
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
import DiaryForm from '../components/DiaryForm.vue'
import { diaryApi, type DiaryFormValue, type DiaryPayload } from '../api/diary.api'

const route = useRoute()
const router = useRouter()
const auth = useAuthStore()
const preview = usePreviewStore()
const timeline = useTimelineStore()
const isEdit = route.name === 'manage-diary-edit'
const id = String(route.params.id ?? '')
const state = ref<'idle' | 'saving' | 'uncertain' | 'saved' | 'saved-stale'>('idle')
const message = ref('')
const submitted = ref<DiaryPayload>()
const checking = ref(false)
const locked = computed(() => ['uncertain', 'saved', 'saved-stale'].includes(state.value))
const { data: initial, loading, error, retry } = useResource<DiaryFormValue>(async () => {
  if (isEdit) {
    const diary = await diaryApi.get(id)
    return { ...diary, stageId: diary.stageId ?? '', tagNames: [...diary.tagNames], mediaIds: [...diary.mediaIds] }
  }
  const from = route.query.recordDate
  return { title: '', content: '', recordDate: typeof from === 'string' && validDateKey(from) ? from : todayKey(),
    stageId: '', tagNames: [], mediaIds: [] }
})

useUnsavedGuard(() => auth.isLoggedIn && preview.hasDraft)
onBeforeUnmount(() => preview.discard())

async function refreshSaved() {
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

async function save(payload: DiaryPayload) {
  if (state.value !== 'idle') return
  const generation = auth.generation
  state.value = 'saving'
  message.value = ''
  submitted.value = payload
  preview.markSaving()
  try {
    if (isEdit) await diaryApi.update(id, payload)
    else await diaryApi.create(payload)
  } catch (cause) {
    if (auth.generation !== generation) return
    preview.saving = false
    if (cause instanceof ApiError && cause.writeUncertain) {
      state.value = 'uncertain'
      message.value = '服务端可能已收到这次保存。请先核对当日记录，避免重复创建。'
    } else {
      state.value = 'idle'
      message.value = cause instanceof Error ? cause.message : '保存失败，草稿已保留。'
    }
    return
  }
  if (auth.generation !== generation) return
  preview.commit()
  timeline.refreshCurrent()
  await refreshSaved()
}
</script>

<template>
  <section class="editor-page">
    <RouterLink class="back-link" to="/manage/diaries">← 日记</RouterLink>
    <p class="folio-kicker">整理我的记录</p>
    <h1 class="folio-title">{{ isEdit ? '编辑日记' : '写下一天' }}</h1>
    <ResourceState :loading="loading" :error="error" label="正在读取日记…" @retry="retry">
      <div v-if="message" class="save-notice" :data-state="state" role="status">
        <p>{{ message }}</p>
        <div v-if="submitted && locked" class="notice-actions">
          <button v-if="state === 'saved-stale'" type="button" class="quiet-button" :disabled="checking" @click="refreshSaved">刷新时间线</button>
          <RouterLink class="quiet-button" :to="'/timeline/day/' + submitted.recordDate">{{ state === 'uncertain' ? '核对当日记录' : '查看这一天' }}</RouterLink>
        </div>
      </div>
      <DiaryForm v-if="initial" :initial="initial" :mode="isEdit ? 'edit' : 'create'"
        :submitting="state === 'saving'" :locked="locked" @submit="save" @cancel="router.push('/manage/diaries')" />
    </ResourceState>
  </section>
</template>

<style scoped>
.editor-page { max-width: 800px; margin: auto; }
.back-link { display: inline-block; margin-bottom: 12px; color: var(--accent-deep); }
.save-notice { padding: 12px 15px; margin-bottom: 12px; background: var(--accent-soft); border: 1px solid var(--line-strong); border-radius: var(--radius); }
.save-notice[data-state="uncertain"], .save-notice[data-state="idle"] { color: var(--warning); background: var(--surface); }
.notice-actions { display: flex; gap: 8px; flex-wrap: wrap; margin-top: 8px; }
</style>
