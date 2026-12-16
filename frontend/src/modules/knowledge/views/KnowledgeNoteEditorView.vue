<script setup lang="ts">
/**
 * 笔记编辑器：新建/编辑共用（/manage/knowledge/notes/new 与 /:id/edit）。
 */
import { computed, onBeforeUnmount, onMounted, reactive, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElButton, ElForm, ElFormItem, ElInput, ElMessage, ElMessageBox, ElOption, ElSelect } from 'element-plus'
import type { FormInstance, FormRules } from 'element-plus'
import { isNoteVersionConflict, knowledgeApi, type KnowledgeNoteSaveRequest } from '@/modules/knowledge/api/knowledge.api'
import { flatCategories, type FlatCategory } from '@/modules/knowledge/utils/category'
import { useAuthStore } from '@/stores/auth'
import type { KnowledgeNote } from '@/shared/types/entities'
import { noteDraftPrefix, readNoteDraft, storeNoteDraft, type NoteEditDraft } from '../noteDraft'
import { isNoteDraftConflict, type NoteDraftFields } from '../api/noteDraft.api'
import { noteDraftLimit, useCloudNoteDraft } from '../useCloudNoteDraft'
import KnowledgeNoteVersionReview from '../components/KnowledgeNoteVersionReview.vue'
import MarkdownEditor from '@/modules/knowledge/components/MarkdownEditor.vue'
import AttachmentPicker from '@/shared/components/AttachmentPicker.vue'
import DraftTextRecovery from '@/shared/components/DraftTextRecovery.vue'
import AppLoading from '@/shared/components/AppLoading.vue'
import { useUnsavedGuard } from '@/shared/composables/useUnsavedGuard'
import { isRejectedCreation } from '@/shared/composables/useRecordCreation'
import { PATHS } from '@/shared/constants/paths'
import { listOrigin } from '@/shared/composables/useListVisit'
import { useSearchReturn } from '@/modules/search/composables/useSearchReturn'
import { ApiError } from '@/shared/api/http'

const route = useRoute()
const router = useRouter()
const searchReturn = useSearchReturn()

const noteId = typeof route.params.id === 'string' ? route.params.id : ''
const auth = useAuthStore()
const sessionGeneration = auth.generation
let active = true
onBeforeUnmount(() => { active = false })
const isCurrent = () => active && auth.generation === sessionGeneration
const list = listOrigin(route.query.fromList, PATHS.knowledgeNotes)
const returnTarget = computed(() => noteId && route.query.read === '1'
  ? { path: PATHS.noteRead(noteId), query: { fromSearch: route.query.fromSearch, fromList: route.query.fromList } }
  : searchReturn.value ?? list ?? PATHS.knowledgeNotes)
const cloudKey = noteId ? 'edit.' + noteId : 'new.' + String(route.query.draft ?? '')
const draftKey = auth.user ? noteDraftPrefix + auth.user.id + '.' + (noteId || cloudKey) : ''
const cloud = useCloudNoteDraft(cloudKey, draftKey)
const expectedVersion = ref<number | null>(null)
const needsVersionReview = ref(false)
const draftStorageFailed = ref(false)
const isEdit = computed(() => noteId !== '')

const loading = ref(true)
const loadFailed = ref(false)
const recoverableDraft = ref<NoteEditDraft>()
function recoverText(draft?: NoteDraftFields | NoteEditDraft | null) {
  if (draft) return { title: draft.title, content: draft.contentMarkdown, mediaIds: draft.mediaIds }
}
const categoryOptions = ref<FlatCategory[]>([])
const creatingCategory = ref(false)
const previewing = ref(false)
const categorySelect = ref<InstanceType<typeof ElSelect>>()
const formRef = ref<FormInstance>()
const form = reactive({ title: '', categoryId: '', contentMarkdown: '' })
const mediaIds = ref<string[]>([])
const savedSnapshot = ref('')
const saving = ref(false)
const uploading = ref(false)
const createUncertain = ref(false)
const pendingCreation = ref<{ payload: KnowledgeNoteSaveRequest; revision: number }>()
const leaving = ref(false)
const draftAction = ref(false)
const cancelling = ref(false)
const editorBusy = computed(() => saving.value || cancelling.value || draftAction.value)
const locked = computed(() => editorBusy.value || createUncertain.value)
const draftMessage = ref('')

const rules: FormRules = {
  title: [
    { required: true, whitespace: true, message: '请输入标题', trigger: 'blur' },
    { max: 200, message: '标题最长 200 字', trigger: 'blur' },
  ],
  categoryId: [{ required: true, message: '请选择分类', trigger: 'change' }],
}

async function createRootCategory() {
  if (saving.value || creatingCategory.value || createUncertain.value) return
  categorySelect.value?.blur()
  creatingCategory.value = true
  try {
    const answer = await ElMessageBox.prompt('新分类会保存在知识分类中。', '新建分类', {
      inputPlaceholder: '例如，摄影构图',
      inputValidator: value => !!value?.trim() && value.trim().length <= 100 || '请输入 1 至 100 个字符',
      confirmButtonText: '创建并选用',
      cancelButtonText: '取消',
    }).catch(() => null)
    if (!answer || auth.generation !== sessionGeneration) return
    const name = answer.value.trim()
    const { id } = await knowledgeApi.createCategory({ name, parentId: null, sortOrder: 0 })
    if (auth.generation !== sessionGeneration) return
    categoryOptions.value.push({ id, name, depth: 0 })
    form.categoryId = id
    formRef.value?.clearValidate('categoryId')
  } catch (cause) {
    if (cause instanceof ApiError && cause.writeUncertain && auth.generation === sessionGeneration) {
      ElMessage.warning('分类创建结果待确认，请先核对分类列表。')
      const categories = await knowledgeApi.getCategoryTree().catch(() => null)
      if (categories && auth.generation === sessionGeneration) categoryOptions.value = flatCategories(categories)
    }
  } finally {
    creatingCategory.value = false
  }
}

type NoteFields = Omit<NoteEditDraft, 'expectedVersion'>

function serializeNoteDraft(note: NoteFields = { ...form, mediaIds: mediaIds.value }): string {
  return JSON.stringify([note.title, note.categoryId, note.contentMarkdown, note.mediaIds])
}

const dirty = computed(() => !loading.value && !loadFailed.value && serializeNoteDraft() !== savedSnapshot.value)
const tooLongToSync = computed(() => cloud.enabled && form.contentMarkdown.length > noteDraftLimit)
const draftConflict = computed(() => cloud.status.value === 'conflict')
const cloudStatus = computed(() => ({
  idle: '', waiting: '正在同步笔记草稿…', syncing: '正在同步笔记草稿…',
  saved: '笔记草稿已同步，可换设备继续。', local: tooLongToSync.value
    ? '正文超过云草稿的 10 万字符上限，当前输入尚未同步，可直接保存正式笔记。'
    : '云端暂未同步，当前输入仍然保留。',
  conflict: '另一处已修改笔记草稿。请核对云端内容，或另存当前输入。',
})[cloud.status.value])
useUnsavedGuard(() => !leaving.value && (
  saving.value || uploading.value || cloud.pendingClear.value || (dirty.value && !cloud.safelySynced.value)
), undefined, cloud.settleClear)

function applyNote(note: NoteFields) {
  form.title = note.title
  form.categoryId = note.categoryId
  form.contentMarkdown = note.contentMarkdown
  mediaIds.value = [...note.mediaIds]
}

function reviewNote(note: KnowledgeNote, useSaved = false) {
  savedSnapshot.value = serializeNoteDraft(note)
  expectedVersion.value = note.version
  if (useSaved) applyNote(note)
  needsVersionReview.value = false
}

function toCloudFields(draft: NoteEditDraft): NoteDraftFields {
  return { title: draft.title, contentMarkdown: draft.contentMarkdown, categoryId: draft.categoryId || null,
    mediaIds: [...draft.mediaIds], baseVersion: draft.expectedVersion }
}

function restoreFields(fields: NoteDraftFields | null) {
  if (fields) applyNote({ ...fields, categoryId: fields.categoryId ?? '' })
  expectedVersion.value = fields?.baseVersion ?? null
}

watch([() => serializeNoteDraft(), dirty, expectedVersion, needsVersionReview], () => {
  if (!draftKey || loading.value || loadFailed.value || auth.generation !== sessionGeneration) return
  const draft = dirty.value || needsVersionReview.value
    ? { ...form, mediaIds: mediaIds.value, expectedVersion: expectedVersion.value } : null
  draftStorageFailed.value = !storeNoteDraft(draftKey, draft)
  cloud.setFields(draft ? toCloudFields(draft) : null)
})


async function loadNoteEditor() {
  loading.value = true
  loadFailed.value = false
  try {
    const local = readNoteDraft(draftKey)
    recoverableDraft.value = local
    // 即使原记录或分类已不能读取，也要保留单独取回草稿文字的路径。
    const [record, cloudFields] = await Promise.all([
      Promise.all([
        knowledgeApi.getCategoryTree().then((t) => flatCategories(t)),
        isEdit.value ? knowledgeApi.getNote(noteId) : Promise.resolve(null),
      ]).catch(() => null),
      cloud.initialize(local ? toCloudFields(local) : undefined),
    ])
    if (!record) {
      loadFailed.value = true
      return
    }
    const [categories, note] = record
    categoryOptions.value = categories
    if (!isCurrent()) return
    if (note) {
      reviewNote(note, true)
    } else {
      savedSnapshot.value = serializeNoteDraft()
    }
    const recovered = local ? toCloudFields(local) : cloudFields
    if (recovered) {
      restoreFields(recovered)
      needsVersionReview.value = !!note && expectedVersion.value !== note.version
    }
  } catch {
    loadFailed.value = true
  } finally {
    loading.value = false
  }
}
onMounted(loadNoteEditor)

async function saveNote() {
  if (needsVersionReview.value || draftConflict.value) return
  if (locked.value || uploading.value || creatingCategory.value || !isCurrent()) return
  if (!form.contentMarkdown.trim()) {
    ElMessage.warning('请输入笔记正文')
    return
  }
  saving.value = true
  try {
    const valid = await formRef.value?.validate().catch(() => false)
    if (!valid || !isCurrent()) return
    await cloud.pause()
    if (!isCurrent() || draftConflict.value) return
    const snapshotAtSave = serializeNoteDraft()
    const payload = { ...form, mediaIds: [...mediaIds.value] }
    const revision = cloud.publishRevision.value
    if (isEdit.value) {
      if (expectedVersion.value === null) return
      await knowledgeApi.updateNote(noteId, { ...payload, expectedVersion: expectedVersion.value }, revision)
      if (!isCurrent()) return
      expectedVersion.value++
    } else {
      if (revision !== undefined) pendingCreation.value = { payload, revision }
      await knowledgeApi.createNote(payload, revision, revision === undefined ? undefined : cloudKey)
      if (!isCurrent()) return
      pendingCreation.value = undefined
    }
    savedSnapshot.value = snapshotAtSave
    cloud.setFields(null)
    ElMessage.success(isEdit.value ? '笔记已更新' : '笔记已创建')
    if (!dirty.value) {
      leaving.value = true
      await router.push(returnTarget.value)
    }
  } catch (cause) {
    if (!isCurrent()) return
    if (isNoteVersionConflict(cause)) needsVersionReview.value = true
    if (isNoteDraftConflict(cause)) await cloud.publishConflict()
    createUncertain.value = !isEdit.value && cause instanceof ApiError && cause.writeUncertain
    if (!createUncertain.value) pendingCreation.value = undefined
  } finally {
    saving.value = false
    leaving.value = false
    if (!createUncertain.value) cloud.resume()
  }
}

async function retryCreation() {
  const pending = pendingCreation.value
  if (!pending || editorBusy.value || !isCurrent()) return
  saving.value = true
  try {
    await knowledgeApi.createNote(pending.payload, pending.revision, cloudKey)
    if (!isCurrent()) return
    pendingCreation.value = undefined
    createUncertain.value = false
    savedSnapshot.value = serializeNoteDraft()
    storeNoteDraft(draftKey, null)
    cloud.setFields(null)
    ElMessage.success('笔记已创建')
    leaving.value = true
    await router.push(returnTarget.value)
  } catch (cause) {
    if (!isCurrent()) return
    if (isNoteDraftConflict(cause) || isRejectedCreation(cause)) {
      pendingCreation.value = undefined
      createUncertain.value = false
      if (isNoteDraftConflict(cause)) await cloud.publishConflict()
    }
  } finally {
    saving.value = false
    leaving.value = false
    if (!createUncertain.value) cloud.resume()
  }
}

async function cancelNoteEditing() {
  if (editorBusy.value || uploading.value || creatingCategory.value) return
  if (loading.value || loadFailed.value) {
    await router.push(returnTarget.value)
    return
  }
  if (dirty.value && !createUncertain.value) {
    try { await ElMessageBox.confirm('放弃这次未保存的笔记草稿？', '取消编辑') }
    catch { return }
  }
  if (!isCurrent() || editorBusy.value || uploading.value || creatingCategory.value) return
  cancelling.value = true
  try {
    if (!createUncertain.value) await cloud.discard()
    if (!isCurrent()) return
    leaving.value = true
    const failure = await router.push(returnTarget.value)
    if (!failure && draftKey && !createUncertain.value) storeNoteDraft(draftKey, null)
    if (failure && !createUncertain.value) cloud.resume()
  } catch (cause) {
    draftMessage.value = cause instanceof Error ? cause.message : '暂时无法删除云草稿，请重试。'
    if (!createUncertain.value) cloud.resume()
  } finally {
    leaving.value = false
    cancelling.value = false
  }
}

async function resolveDraft(useRemote: boolean) {
  if (locked.value || uploading.value || creatingCategory.value) return
  draftAction.value = true
  draftMessage.value = ''
  try {
    if (!useRemote) {
      if (await cloud.saveCopy()) draftMessage.value = '已另存为新草稿，可以从笔记云草稿列表打开。'
      return
    }
    await ElMessageBox.confirm('使用云端草稿会替换当前输入。', '使用云端草稿')
    const latest = isEdit.value ? await knowledgeApi.getNote(noteId) : null
    const fields = await cloud.chooseRemote()
    if (latest) reviewNote(latest, true)
    else applyNote({ title: '', categoryId: '', contentMarkdown: '', mediaIds: [] })
    if (fields) restoreFields(fields)
    needsVersionReview.value = !!latest && expectedVersion.value !== latest.version
  } catch (cause) {
    if (cause !== 'cancel' && cause !== 'close') draftMessage.value = '草稿操作失败，请重试。'
  } finally {
    draftAction.value = false
  }
}
</script>

<template>
  <section class="page scroll-page">
    <header class="writing-head">
      <h1 class="page-title">{{ isEdit ? '编辑笔记' : '新建笔记' }}</h1>
      <div class="head-actions">
        <ElButton :disabled="editorBusy || uploading || creatingCategory" @click="cancelNoteEditing">{{ createUncertain ? '返回列表核对' : route.query.read === '1' ? '返回笔记' : searchReturn ? '返回搜索结果' : '取消' }}</ElButton>
        <ElButton type="primary" :loading="saving" :disabled="editorBusy || loading || loadFailed || uploading || creatingCategory || createUncertain || needsVersionReview || draftConflict" @click="saveNote">保存笔记</ElButton>
      </div>
    </header>

    <div v-if="createUncertain" role="alert">
      <p>保存结果待确认，{{ pendingCreation ? '可以重试原请求或返回列表核对。' : '请返回列表核对。' }}</p>
      <ElButton v-if="pendingCreation" :disabled="editorBusy" @click="retryCreation">重试原请求</ElButton>
    </div>
    <AppLoading v-if="loading" />
    <div v-else-if="loadFailed" class="state">
      <p role="alert">暂时无法读取笔记</p>
      <DraftTextRecovery :local="recoverText(recoverableDraft)" :remote="recoverText(cloud.remote.value)" />
      <ElButton class="state-btn" @click="loadNoteEditor">重试</ElButton>
    </div>
    <ElForm v-else ref="formRef" :disabled="locked" :model="form" :rules="rules" label-position="top" class="note-paper book-paper scroll-content" aria-label="笔记内容" @submit.prevent>
      <KnowledgeNoteVersionReview v-if="needsVersionReview" :id="noteId" :categories="categoryOptions"
        :disabled="editorBusy || uploading"
        @reviewed="reviewNote($event)" @use-saved="reviewNote($event, true)" />
      <p v-if="draftStorageFailed" role="status">草稿仅保留在当前页面，关闭或刷新前请先复制内容。</p>
      <p v-if="cloudStatus" role="status">{{ cloudStatus }}</p>
      <p v-if="draftMessage" role="status">{{ draftMessage }}</p>
      <div v-if="draftConflict" class="draft-actions">
        <details v-if="cloud.remote.value">
          <summary>核对云端内容</summary>
          <p>{{ cloud.remote.value.title || '未命名笔记' }}</p>
          <pre>{{ cloud.remote.value.contentMarkdown }}</pre>
        </details>
        <ElButton :disabled="locked || uploading" @click="resolveDraft(true)">使用云端内容</ElButton>
        <ElButton :disabled="locked || uploading || !dirty" @click="resolveDraft(false)">另存当前输入</ElButton>
      </div>
      <ElButton v-else-if="cloud.status.value === 'local' && !tooLongToSync" @click="cloud.retry">重试同步</ElButton>
      <div class="writing-tools">
        <ElFormItem prop="categoryId" class="form-cat">
          <ElSelect v-if="categoryOptions.length" ref="categorySelect" v-model="form.categoryId" aria-label="所属分类（必填）" placeholder="选择分类">
            <ElOption v-for="opt in categoryOptions" :key="opt.id" :label="`${'　'.repeat(opt.depth)}${opt.name}`" :value="opt.id" />
            <template #footer>
              <button type="button" class="add-category" :disabled="creatingCategory || locked" @click="createRootCategory">＋ 新建分类</button>
            </template>
          </ElSelect>
          <button v-else type="button" class="add-category" :disabled="creatingCategory || locked" @click="createRootCategory">＋ 新建分类</button>
        </ElFormItem>
        <div class="mode" role="group" aria-label="笔记模式">
          <button type="button" :aria-pressed="!previewing" @click="previewing = false">编辑</button>
          <button type="button" :aria-pressed="previewing" @click="previewing = true">预览</button>
        </div>
      </div>
      <ElFormItem prop="title" class="note-heading">
        <ElInput v-model="form.title" placeholder="笔记标题" aria-label="笔记标题（必填）" />
      </ElFormItem>
      <MarkdownEditor v-model="form.contentMarkdown" :previewing="previewing" :disabled="locked" />
      <div class="note-footer">
        <AttachmentPicker v-model="mediaIds" :disabled="locked" @uploading="uploading = $event" />
      </div>
    </ElForm>
  </section>
</template>

<style scoped>
.page {
  display: flex;
  flex-direction: column;
  gap: 12px;
  max-width: 920px;
  margin: 0 auto;
}
.writing-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
}
.page-title {
  font: 600 clamp(20px, 2.3vw, 28px)/1.4 var(--font-serif);
  color: var(--ink);
}
.head-actions {
  display: flex;
  gap: 8px;
}
.head-actions :deep(.el-button + .el-button) { margin-left: 0; }
.note-paper {
  background: var(--paper-background);
  border: 1px solid var(--line);
  border-radius: var(--radius-card);
  box-shadow: var(--paper-shadow), var(--shadow-card);
  padding: clamp(16px, 2vw, 26px) clamp(22px, 4vw, 46px);
  scrollbar-gutter: auto;
}
.writing-tools {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 10px;
  margin-bottom: 20px;
}
.form-cat {
  min-width: 0;
  flex: 0 1 220px;
  margin: 0;
}
.form-cat :deep(.el-select__wrapper) { min-height: 40px; background: var(--bg); box-shadow: none; }
.form-cat :deep(.el-select__wrapper.is-focused) { box-shadow: inset 0 0 0 1px var(--accent); }
.add-category, .mode button {
  background: transparent; color: var(--accent-deep); border: none;
  padding: 0 12px; border-radius: 9px; font: var(--type-meta); min-height: 38px;
}
.mode { display: flex; flex: none; padding: 3px; border-radius: 12px; background: var(--bg); }
.mode button { color: var(--muted); }
.mode button[aria-pressed=true], .add-category:hover { color: var(--accent-deep); background: var(--accent-soft); }
.note-heading { margin: 0 0 8px; }
.note-heading.is-error { margin-bottom: 20px; }
.note-footer { padding-top: 12px; border-top: 1px solid var(--line); }
.note-footer :deep(.attachments) { display: flex; flex-wrap: wrap; align-items: center; gap: 8px 14px; }
.note-footer :deep(.attached-grid) { width: 100%; }
.note-paper > p { margin-bottom: 12px; color: var(--muted); }
.draft-actions {
  margin-block: 12px;
}
.draft-actions pre {
  max-height: 12rem;
  overflow: auto;
  white-space: pre-wrap;
  overflow-wrap: anywhere;
}
.state {
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 8px;
}
.state-btn {
  align-self: center;
}
.note-heading :deep(.el-input__wrapper) {
  background: transparent;
  border-radius: 0;
  box-shadow: 0 1px var(--line);
  padding: 0 4px 8px;
}
.note-heading :deep(.is-focus) { box-shadow: 0 1px var(--accent); }
.note-heading :deep(input) { font: 600 clamp(23px, 2.4vw, 30px)/1.4 var(--font-serif); height: 1.5em; }
.writing-head { flex-wrap: wrap; gap: 10px; }
@media (max-width: 480px) {
  .mode button, .add-category { padding-inline: 9px; }
  .head-actions :deep(.el-button) { padding-inline: 10px; }
}
</style>
