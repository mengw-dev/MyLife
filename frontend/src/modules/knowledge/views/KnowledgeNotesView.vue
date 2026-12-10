<script setup lang="ts">
import { deletionMessage } from '@/modules/trash/deletionMessage'
import RecordActions from '@/shared/components/RecordActions.vue'
/**
 * 知识笔记列表：分页 + 关键字/分类筛选 + 增删改入口。
 */
import { onMounted, reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElButton, ElInput, ElMessage, ElMessageBox, ElOption, ElSelect } from 'element-plus'
import { knowledgeApi } from '@/modules/knowledge/api/knowledge.api'
import { cloudNoteAvailable } from '@/modules/knowledge/api/noteDraft.api'
import { useAuthStore } from '@/stores/auth'
import { flatCategories, type FlatCategory } from '@/modules/knowledge/utils/category'
import AppEmpty from '@/shared/components/AppEmpty.vue'
import AppLoading from '@/shared/components/AppLoading.vue'
import { useLatestPage } from '@/shared/composables/useLatestPage'
import AppPagination from '@/shared/components/AppPagination.vue'
import type { KnowledgeNote } from '@/shared/types/entities'
import { PATHS } from '@/shared/constants/paths'
import { toDateKey } from '@/shared/utils/date'

const router = useRouter()
const auth = useAuthStore()

const { loading, failed, records: notes, total, loadPage } = useLatestPage<KnowledgeNote>()
const categoryOptions = ref<FlatCategory[]>([])

const query = reactive({ page: 1, pageSize: 10, keyword: '', categoryId: '' })
const applied = ref({ keyword: '', categoryId: '' })

function loadNotePage() {
  return loadPage(() => knowledgeApi.listNotes({
    page: query.page,
    pageSize: query.pageSize,
    keyword: applied.value.keyword || undefined,
    categoryId: applied.value.categoryId || undefined,
  }))
}

async function loadCategories() {
  try {
    categoryOptions.value = flatCategories(await knowledgeApi.getCategoryTree())
  } catch {
    // 分类下拉加载失败不阻断列表
  }
}

onMounted(() => {
  loadNotePage()
  loadCategories()
})

function applyNoteFilters() {
  applied.value = { keyword: query.keyword.trim(), categoryId: query.categoryId }
  query.page = 1
  loadNotePage()
}

function onPageChange(payload: { page: number; pageSize: number }) {
  query.page = payload.page
  query.pageSize = payload.pageSize
  loadNotePage()
}

function addNote() {
  router.push(PATHS.noteNew)
}

function editNote(id: string) {
  router.push(PATHS.noteEdit(id))
}

async function removeNote(note: KnowledgeNote) {
  try {
    await ElMessageBox.confirm(deletionMessage(note.title), '删除笔记', {
      type: 'warning',
      confirmButtonText: '删除',
      cancelButtonText: '取消',
    })
  } catch {
    return
  }
  try {
    await knowledgeApi.deleteNote(note.id)
    ElMessage.success('笔记已删除')
    if (notes.value.length === 1 && query.page > 1) query.page--
    loadNotePage()
  } catch {
    // 业务错误已由拦截器提示
  }
}

function resolveCategoryName(id: string): string {
  return categoryOptions.value.find((c) => c.id === id)?.name ?? '未分类'
}

function formatNoteDate(iso: string): string {
  return toDateKey(new Date(iso))
}
</script>

<template>
  <section class="page scroll-page">
    <header class="page-head">
      <h1 class="page-title">知识笔记</h1>
      <div>
        <ElButton v-if="cloudNoteAvailable && auth.user && !auth.user.trial" @click="router.push({ name: 'note-drafts' })">云草稿</ElButton>
        <ElButton type="primary" @click="addNote">新建笔记</ElButton>
      </div>
    </header>

    <div class="filter-bar">
      <ElInput v-model="query.keyword" aria-label="笔记关键词" placeholder="搜索笔记标题或正文" clearable class="filter-keyword" @keyup.enter="applyNoteFilters" @clear="applyNoteFilters" />
      <ElSelect v-model="query.categoryId" placeholder="全部分类" clearable class="filter-select" @change="applyNoteFilters">
        <ElOption v-for="opt in categoryOptions" :key="opt.id" :label="opt.name" :value="opt.id" />
      </ElSelect>
      <ElButton @click="applyNoteFilters">搜索</ElButton>
    </div>

    <AppLoading v-if="loading" />
    <div v-else-if="failed" class="state">
      <AppEmpty text="笔记加载失败" />
      <ElButton class="state-btn" @click="loadNotePage">重试</ElButton>
    </div>
    <div v-else-if="notes.length === 0" class="state">
      <AppEmpty text="没有找到笔记，换个筛选条件或新建一篇吧" />
    </div>
    <ul v-else class="note-list scroll-content" tabindex="0" aria-label="知识笔记列表">
      <li v-for="note in notes" :key="note.id" class="note-item">
        <div class="note-main">
          <h3 class="note-title">{{ note.title }}</h3>
          <p class="note-meta">
            <span class="meta-cat">{{ resolveCategoryName(note.categoryId) }}</span>
            <span class="meta-time">{{ formatNoteDate(note.updatedAt) }}</span>
          </p>
        </div>
        <RecordActions @edit="editNote(note.id)" @remove="removeNote(note)" />
      </li>
    </ul>

    <AppPagination
      v-if="!loading && !failed && total > 0"
      :page="query.page"
      :page-size="query.pageSize"
      :total="total"
      @change="onPageChange"
    />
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
.filter-bar {
  display: flex;
  gap: 10px;
  flex-wrap: wrap;
  align-items: center;
}
.filter-keyword {
  flex: 1 1 220px;
  min-width: 180px;
}
.filter-select {
  width: 160px;
}
.note-list {
  list-style: none;
  display: flex;
  flex-direction: column;
  gap: 10px;
  margin: 0;
  padding: 0;
}
.note-item {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 14px;
  background: var(--surface);
  border: 1px solid var(--line);
  border-radius: var(--radius-card);
  box-shadow: var(--shadow-card);
  padding: 14px 18px;
}
.note-title {
  font-size: 15px;
  font-weight: 600;
  color: var(--ink);
  margin: 0 0 6px;
}
.note-meta {
  display: flex;
  align-items: center;
  gap: 10px;
  flex-wrap: wrap;
  font-size: 12.5px;
  color: var(--muted);
  margin: 0;
}
.meta-cat {
  color: var(--accent-deep);
}
.meta-time {
  color: var(--muted);
}
.note-actions {
  display: flex;
  gap: 4px;
  flex-shrink: 0;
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
