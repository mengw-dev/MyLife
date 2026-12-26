<script setup lang="ts">
import { ApiError } from '@/shared/api/http'
import { Folder } from '@element-plus/icons-vue'
import { confirmRecordDeletion } from '@/shared/composables/confirmRecordDeletion'
import RecordActions from '@/shared/components/RecordActions.vue'
/**
 * 知识笔记列表：分页 + 关键字/分类筛选 + 增删改入口。
 */
import { computed, onMounted, reactive, ref, watch } from 'vue'
import { useRouter } from 'vue-router'
import { ElButton, ElInput, ElMessage, ElOption, ElSelect } from 'element-plus'
import { knowledgeApi } from '@/modules/knowledge/api/knowledge.api'
import { cloudNoteAvailable } from '@/modules/knowledge/api/noteDraft.api'
import { useAuthStore } from '@/stores/auth'
import { flatCategories, type FlatCategory } from '@/modules/knowledge/utils/category'
import CollectionEmpty from '@/shared/components/CollectionEmpty.vue'
import AppLoading from '@/shared/components/AppLoading.vue'
import { useListVisit } from '@/shared/composables/useListVisit'
import { renderMarkdown } from '@/shared/utils/markdown'
import { useLatestPage } from '@/shared/composables/useLatestPage'
import AppPagination from '@/shared/components/AppPagination.vue'
import type { KnowledgeNote } from '@/shared/types/entities'
import { readPageNumber } from '@/shared/utils/pagination'
import { PATHS } from '@/shared/constants/paths'
import { timestampDate } from '@/shared/utils/date'

const router = useRouter()
const auth = useAuthStore()

const { loading, failed, records: notes, total, loadPage } = useLatestPage<KnowledgeNote>()
const categoryOptions = ref<FlatCategory[]>([])
const categoryStatus = ref<'loading' | 'ready' | 'failed'>('loading')

const visit = useListVisit(loading)
function listFilters() {
  const source = visit.route.query
  return {
    keyword: typeof source.keyword === 'string' ? source.keyword : '',
    categoryId: typeof source.categoryId === 'string' && /^\d+$/.test(source.categoryId) ? source.categoryId : '',
  }
}
const applied = ref(listFilters())
const query = reactive({ page: visit.initialPage, pageSize: visit.initialSize, ...applied.value })
const previews = computed(() => notes.value.map(note => {
  const safe = renderMarkdown(note.contentMarkdown || '')
  const doc = new DOMParser().parseFromString(safe, 'text/html')
  doc.querySelectorAll('p,h1,h2,h3,h4,h5,h6,li,br,pre,tr').forEach(block => block.after('\n'))
  const lines = (doc.body.textContent || '').split('\n').map(line => line.trim()).filter(Boolean)
  if (lines[0] === note.title.trim()) lines.shift()
  return lines.join(' ').slice(0, 280)
}))
const firstNote = computed(() => !loading.value && !failed.value && total.value === 0
  && !applied.value.keyword && !applied.value.categoryId)

function clearNoteFilters() {
  query.keyword = ''
  selectCategory('')
}

function loadNotePage() {
  visit.sync(query.page, query.pageSize, { keyword: applied.value.keyword || undefined, categoryId: applied.value.categoryId || undefined })
  return loadPage(() => knowledgeApi.listNotes({
    page: query.page,
    pageSize: query.pageSize,
    keyword: applied.value.keyword || undefined,
    categoryId: applied.value.categoryId || undefined,
  }))
}

async function loadCategories() {
  categoryStatus.value = 'loading'
  try {
    categoryOptions.value = flatCategories(await knowledgeApi.getCategoryTree())
    categoryStatus.value = 'ready'
  } catch {
    categoryStatus.value = 'failed'
  }
}

onMounted(() => {
  loadNotePage()
  loadCategories()
})

// 留在同一条路由时也要响应新的目录链接；本页主动同步 URL 时不重复请求。
watch(() => visit.route.query, source => {
  if (visit.route.path !== PATHS.knowledgeNotes) return
  const filters = listFilters()
  const page = readPageNumber(source.page)
  const pageSize = readPageNumber(source.pageSize, 10, 100)
  if (page === query.page && pageSize === query.pageSize
    && filters.keyword === applied.value.keyword && filters.categoryId === applied.value.categoryId) return
  applied.value = filters
  Object.assign(query, filters, { page, pageSize })
  loadNotePage()
})

function applyNoteFilters() {
  applied.value = { keyword: query.keyword.trim(), categoryId: query.categoryId }
  query.page = 1
  loadNotePage()
}

function selectCategory(id: string) {
  query.categoryId = id
  applyNoteFilters()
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
  visit.remember(id)
  router.push({ path: PATHS.noteEdit(id), query: { fromList: visit.route.fullPath } })
}

async function removeNote(note: KnowledgeNote) {
  try {
    await confirmRecordDeletion(note.title, '删除笔记')
  } catch {
    return
  }
  try {
    await knowledgeApi.deleteNote(note.id, note.version)
    ElMessage.success('笔记已删除')
    if (notes.value.length === 1 && query.page > 1) query.page--
    loadNotePage()
  } catch (cause) {
    if (cause instanceof ApiError && cause.code === 40903) void loadNotePage()
  }
}

function resolveCategoryName(id: string): string {
  if (categoryStatus.value === 'loading') return '正在读取分类…'
  if (categoryStatus.value === 'failed') return '分类暂不可用'
  return categoryOptions.value.find((c) => c.id === id)?.name ?? (id ? '分类已变化' : '未分类')
}

function formatNoteDate(iso: string): string {
  return timestampDate(iso)
}
</script>

<template>
  <section class="page scroll-page" :class="{ introductory: firstNote }">
    <header class="page-head">
      <h1 class="page-title">知识笔记</h1>
      <div class="note-tools">
        <RouterLink :to="PATHS.knowledgeCategories">整理分类</RouterLink>
        <ElButton v-if="cloudNoteAvailable && auth.user && !auth.user.trial" @click="router.push({ name: 'note-drafts' })">云草稿</ElButton>
        <ElButton v-if="!firstNote" type="primary" @click="addNote">新建笔记</ElButton>
      </div>
    </header>

    <p v-if="categoryStatus === 'failed'" role="alert">
      暂时无法读取分类，不影响浏览笔记。<ElButton @click="loadCategories">重试读取分类</ElButton>
    </p>
    <CollectionEmpty v-if="firstNote" title="写下第一篇笔记" description="记下一句喜欢的话，或一个新想法。"
      action="新建笔记" @action="addNote" />
    <div v-else class="notebook scroll-content">
      <nav v-if="categoryOptions.length" class="categories" aria-label="笔记分类">
        <button type="button" :aria-pressed="!query.categoryId" @click="selectCategory('')">全部笔记</button>
        <button v-for="opt in categoryOptions" :key="opt.id" type="button" :aria-pressed="query.categoryId === opt.id"
          :style="{ paddingInlineStart: 14 + Math.min(opt.depth, 6) * 14 + 'px' }"
          @click="selectCategory(opt.id)">
          <Folder aria-hidden="true" />{{ opt.name }}
        </button>
      </nav>
      <div class="notes">
        <div class="filter-bar">
          <ElInput v-model="query.keyword" aria-label="笔记关键词" placeholder="搜索笔记标题或正文" clearable class="filter-keyword" @keyup.enter="applyNoteFilters" @clear="applyNoteFilters" />
          <ElSelect v-if="categoryOptions.length" v-model="query.categoryId" placeholder="全部分类" clearable class="filter-select" @change="applyNoteFilters">
            <ElOption v-for="opt in categoryOptions" :key="opt.id" :label="opt.name" :value="opt.id" />
          </ElSelect>
          <ElButton @click="applyNoteFilters">搜索</ElButton>
        </div>

        <AppLoading v-if="loading && !notes.length" />
        <div v-else-if="failed" class="state">
          <p role="alert">暂时无法读取笔记</p>
          <ElButton class="state-btn" @click="loadNotePage">重试</ElButton>
        </div>
        <CollectionEmpty v-else-if="notes.length === 0" filtered
          :title="applied.keyword ? '没找到与「' + applied.keyword + '」相关的笔记' : '这个分类下还没有笔记'"
          description="换个关键词，或回到全部笔记。" action="清除筛选" @action="clearNoteFilters" />
        <ul :inert="loading" :aria-busy="loading" v-else data-reading-list class="note-list scroll-content" tabindex="0" aria-label="知识笔记列表">
          <li v-for="(note, index) in notes" :key="note.id" class="note-item">
            <RouterLink class="note-main" :data-reading-id="note.id" @click="visit.remember(note.id)"
              :to="{ path: PATHS.noteRead(note.id), query: { fromList: visit.route.fullPath } }">
              <h3 class="note-title">{{ note.title }}</h3>
              <p v-if="previews[index]" class="excerpt">{{ previews[index] }}</p>
              <p class="note-meta">
                <span class="meta-cat">{{ resolveCategoryName(note.categoryId) }}</span>
                <span class="meta-time">{{ formatNoteDate(note.updatedAt) }}</span>
              </p>
            </RouterLink>
            <RecordActions collapse-edit @edit="editNote(note.id)" @remove="removeNote(note)" />
          </li>
        </ul>

        <AppPagination :inert="loading"
          v-if="!failed && total > 0"
          :page="query.page"
          :page-size="query.pageSize"
          :total="total"
          @change="onPageChange"
        />
      </div>
    </div>
  </section>
</template>

<style scoped>
.page {
  display: flex;
  flex-direction: column;
  gap: 16px;
}
.introductory { min-height: min(70dvh, 720px); }
.page-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
}
.page-title {
  font: 600 clamp(24px, 3vw, 32px)/1.4 var(--font-serif);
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
.page-head, .note-tools { display: flex; align-items: center; flex-wrap: wrap; gap: 12px; }
.note-tools a { color: var(--accent-deep); font: var(--type-meta); }
.notebook { display: flex; gap: 22px; align-items: start; }
.notes { flex: 1; min-width: 0; }
.categories { flex: 0 0 22%; display: grid; gap: 5px; }
.categories button { border: 0; color: var(--ink-2); background: transparent; padding: 11px 14px; text-align: left; overflow-wrap: anywhere; border-radius: var(--radius); }
.categories button[aria-pressed="true"] { background: var(--accent-soft); color: var(--accent-deep); font-weight: 600; }
.categories button:hover { background: var(--bg-soft); }
.note-list { margin-block: 18px; padding: 0 20px; border-radius: var(--radius-card); background: var(--surface); }
.note-item { display: flex; align-items: center; justify-content: space-between; gap: 14px; padding: 20px 0; }
.page { max-width:1120px; margin-inline:auto; }
.note-main { flex:1; min-width: 0; overflow-wrap: anywhere; }
@media (min-width: 761px) { .filter-select { display: none; } }
@media (max-width: 760px) {
  .categories { display: none; }
  .filter-keyword { flex-basis: 100%; }
  .filter-select { flex: 1; }
}
.excerpt { color:var(--ink-2); display:-webkit-box; -webkit-box-orient:vertical; -webkit-line-clamp:1; overflow:hidden; line-height:1.65; }
.note-main:is(:hover,:focus-visible) .note-title { color:var(--accent-deep); }
@media(max-width:760px) { .excerpt { -webkit-line-clamp:2; } .note-list { padding-inline:14px; } .note-item { gap:4px; align-items:start; } }
.note-title {
  font: 600 18px/1.5 var(--font-serif);
  font-weight: 600;
  color: var(--ink);
  margin: 0 0 6px;
}
.categories svg { width: 16px; margin-right: 6px; vertical-align: -2px; }
.note-meta {
  display: flex;
  align-items: center;
  gap: 4px 16px;
  flex-wrap: wrap;
  font: var(--type-meta);
  color: var(--muted);
  margin: 6px 0 0;
}
.meta-cat {
  color: var(--accent-deep);
}
.meta-time {
  color: var(--muted);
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
@media (max-width: 580px) {
  .note-tools:has(.el-button--primary) { width: 100%; }
  .note-tools .el-button--primary { margin-left: auto; }
}
</style>
