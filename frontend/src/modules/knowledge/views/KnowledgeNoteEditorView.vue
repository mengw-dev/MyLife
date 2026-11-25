<script setup lang="ts">
/**
 * 笔记编辑器：新建/编辑共用（/manage/knowledge/notes/new 与 /:id/edit）。
 */
import { computed, onMounted, reactive, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElButton, ElForm, ElFormItem, ElInput, ElMessage, ElOption, ElSelect } from 'element-plus'
import type { FormInstance, FormRules } from 'element-plus'
import { knowledgeApi } from '@/modules/knowledge/api/knowledge.api'
import { flatCategories, type FlatCategory } from '@/modules/knowledge/utils/category'
import MarkdownEditor from '@/modules/knowledge/components/MarkdownEditor.vue'
import AttachmentPicker from '@/shared/components/AttachmentPicker.vue'
import AppEmpty from '@/shared/components/AppEmpty.vue'
import AppLoading from '@/shared/components/AppLoading.vue'
import { useUnsavedGuard } from '@/shared/composables/useUnsavedGuard'
import { PATHS } from '@/shared/constants/paths'
import { useSearchReturn } from '@/modules/search/composables/useSearchReturn'

const route = useRoute()
const router = useRouter()
const searchReturn = useSearchReturn()

const noteId = typeof route.params.id === 'string' ? route.params.id : ''
const isEdit = computed(() => noteId !== '')

const loading = ref(true)
const loadFailed = ref(false)
const categoryOptions = ref<FlatCategory[]>([])
const formRef = ref<FormInstance>()
const form = reactive({ title: '', categoryId: '', contentMarkdown: '' })
const mediaIds = ref<string[]>([])
const savedSnapshot = ref('')
const saving = ref(false)
const uploading = ref(false)

const rules: FormRules = {
  title: [{ required: true, message: '请输入标题', trigger: 'blur' }],
  categoryId: [{ required: true, message: '请选择分类', trigger: 'change' }],
}

function serializeNoteDraft(): string {
  return JSON.stringify({
    title: form.title,
    categoryId: form.categoryId,
    contentMarkdown: form.contentMarkdown,
    mediaIds: mediaIds.value,
  })
}

const dirty = computed(() => !loading.value && !loadFailed.value && serializeNoteDraft() !== savedSnapshot.value)
useUnsavedGuard(() => dirty.value)

async function loadNoteEditor() {
  loading.value = true
  loadFailed.value = false
  try {
    const [categories, note] = await Promise.all([
      knowledgeApi.getCategoryTree().then((t) => flatCategories(t)),
      isEdit.value ? knowledgeApi.getNote(noteId) : Promise.resolve(null),
    ])
    categoryOptions.value = categories
    if (note) {
      form.title = note.title
      form.categoryId = note.categoryId
      form.contentMarkdown = note.contentMarkdown
      mediaIds.value = [...note.mediaIds]
    }
    savedSnapshot.value = serializeNoteDraft()
  } catch {
    loadFailed.value = true
  } finally {
    loading.value = false
  }
}
onMounted(loadNoteEditor)

async function saveNote() {
  if (saving.value || uploading.value) return
  saving.value = true
  try {
    const valid = await formRef.value?.validate().catch(() => false)
    if (!valid) return
    const snapshotAtSave = serializeNoteDraft()
    const payload = { ...form, mediaIds: [...mediaIds.value] }
    if (isEdit.value) await knowledgeApi.updateNote(noteId, payload)
    else await knowledgeApi.createNote(payload)
    savedSnapshot.value = snapshotAtSave
    ElMessage.success(isEdit.value ? '笔记已更新' : '笔记已创建')
    if (!dirty.value) await router.push(searchReturn.value ?? PATHS.knowledgeNotes)
  } catch {
    // 请求失败时保留编辑内容，请求层显示错误。
  } finally {
    saving.value = false
  }
}

function cancelNoteEditing() {
  if (!saving.value && !uploading.value) void router.push(searchReturn.value ?? PATHS.knowledgeNotes)
}
</script>

<template>
  <section class="page scroll-page">
    <header class="page-head">
      <h1 class="page-title">{{ isEdit ? '编辑笔记' : '新建笔记' }}</h1>
      <div class="head-actions">
        <ElButton :disabled="saving || uploading" @click="cancelNoteEditing">{{ searchReturn ? '返回搜索结果' : '取消' }}</ElButton>
        <ElButton type="primary" :loading="saving" :disabled="loading || loadFailed || uploading" @click="saveNote">保存</ElButton>
      </div>
    </header>

    <AppLoading v-if="loading" />
    <div v-else-if="loadFailed" class="state">
      <AppEmpty text="笔记加载失败" />
      <ElButton class="state-btn" @click="loadNoteEditor">重试</ElButton>
    </div>
    <ElForm v-else ref="formRef" :model="form" :rules="rules" label-position="top" class="editor-form scroll-content" tabindex="0" aria-label="笔记内容">
      <ElFormItem label="标题" prop="title">
        <ElInput v-model="form.title" placeholder="笔记标题" />
      </ElFormItem>
      <div class="form-row">
        <ElFormItem label="所属分类" prop="categoryId" class="form-cat">
          <ElSelect v-model="form.categoryId" placeholder="选择分类">
            <ElOption v-for="opt in categoryOptions" :key="opt.id" :label="`${'　'.repeat(opt.depth)}${opt.name}`" :value="opt.id" />
          </ElSelect>
        </ElFormItem>
      </div>
      <ElFormItem label="内容">
        <MarkdownEditor v-model="form.contentMarkdown" />
      </ElFormItem>
      <ElFormItem label="照片附件">
        <AttachmentPicker v-model="mediaIds" :disabled="saving" @uploading="uploading = $event" />
      </ElFormItem>
    </ElForm>
  </section>
</template>

<style scoped>
.page {
  display: flex;
  flex-direction: column;
  gap: 16px;
}
.page-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
}
.page-title {
  font: 600 clamp(24px, 3vw, 32px)/1.4 var(--font-sans);
  color: var(--ink);
}
.head-actions {
  display: flex;
  gap: 8px;
}
.editor-form {
  background: var(--surface);
  border: 1px solid var(--line);
  border-radius: var(--radius-card);
  box-shadow: var(--shadow-card);
  padding: 20px 22px;
}
.form-row {
  display: flex;
  gap: 14px;
}
.form-cat {
  flex: 1;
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
</style>
