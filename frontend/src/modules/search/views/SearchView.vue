<script setup lang="ts">
/**
 * 搜索页：跨日记/笔记/学习/事件的关键词检索，支持类型筛选与命中片段高亮。
 */
import { computed, nextTick, onScopeDispose, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElButton, ElInput, ElRadioButton, ElRadioGroup } from 'element-plus'
import { search } from '../api/search.api'
import type { SearchItem, SearchType } from '../api/search.api'
import { mediaApi } from '@/modules/media/api/media.api'
import DateRangeFields from '@/shared/components/DateRangeFields.vue'
import LifeStageSelect from '@/modules/life-stage/components/LifeStageSelect.vue'
import { validDateKey } from '@/shared/utils/date'
import AppLoading from '@/shared/components/AppLoading.vue'
import AppEmpty from '@/shared/components/AppEmpty.vue'
import AppPagination from '@/shared/components/AppPagination.vue'
import RecordKind from '@/shared/components/RecordKind.vue'
import CatalogToolHeader from '@/modules/library/CatalogToolHeader.vue'
import { PATHS } from '@/shared/constants/paths'
import { useAuthStore } from '@/stores/auth'
import { readPageNumber } from '@/shared/utils/pagination'

const router = useRouter()
const route = useRoute()
const auth = useAuthStore()

const q = ref('')
const from = ref('')
const to = ref('')
const stageId = ref('')
const filterError = ref('')
const filtersOpen = ref(false)
const type = ref<'' | SearchType>('')
const page = computed(() => readPageNumber(route.query.page))
const pageSize = computed(() => readPageNumber(route.query.pageSize, 10, 100))
const list = ref<HTMLUListElement>()
const scrollKey = computed(() => 'mylife.searchPosition.' + auth.user?.id)
const records = ref<SearchItem[]>([])
const total = ref(0)
const loading = ref(false)
const error = ref(false)
const appliedKeyword = computed(() => typeof route.query.q === 'string' ? route.query.q.trim().slice(0, 100) : '')
const appliedType = computed(() => typeOptions.find(option => option.value === route.query.types)?.value || '')
const appliedScope = computed(() => {
  const { from, to, stageId } = route.query
  return {
    from: typeof from === 'string' && validDateKey(from) ? from : undefined,
    to: typeof to === 'string' && validDateKey(to) ? to : undefined,
    stageId: typeof stageId === 'string' && /^[1-9]\d{0,18}$/.test(stageId) ? stageId : undefined,
  }
})
let requestVersion = 0
onScopeDispose(() => { requestVersion++ })

const typeOptions: Array<{ label: string; value: '' | SearchType }> = [
  { label: '全部', value: '' },
  { label: '日记', value: 'diary' },
  { label: '笔记', value: 'note' },
  { label: '学习', value: 'study' },
  { label: '事件', value: 'event' },
  { label: '照片', value: 'media' },
]

const typeLabel: Record<SearchType, string> = {
  diary: '日记',
  note: '笔记',
  study: '学习',
  event: '事件',
  media: '照片',
}

async function runSearch(p: number) {
  const version = ++requestVersion
  const keyword = appliedKeyword.value
  loading.value = true
  error.value = false
  try {
    const res = appliedType.value === 'media'
      ? await mediaApi.list(p, pageSize.value, keyword).then(pageResult => ({
        ...pageResult,
        records: pageResult.records.map(media => ({
          type: 'media' as const, id: media.id,
          date: media.takenDate || media.createdAt.slice(0, 10),
          title: media.originalName.replace(/\.[a-z0-9]+$/i, ''), snippet: media.description || '',
        })),
      }))
      : await search({ q: keyword, types: appliedType.value || undefined, ...appliedScope.value, page: p, pageSize: pageSize.value })
    if (version !== requestVersion) return
    const lastPage = Math.max(1, res.pages)
    if (p > lastPage) {
      await router.replace({ name: 'search', query: { ...route.query, page: lastPage > 1 ? lastPage : undefined } })
      return
    }
    records.value = res.records
    total.value = res.total
  } catch {
    if (version === requestVersion) error.value = true
  } finally {
    if (version === requestVersion) loading.value = false
  }
  if (version !== requestVersion || error.value) return
  await nextTick()
  if (version !== requestVersion) return
  try {
    const saved = JSON.parse(sessionStorage.getItem(scrollKey.value) || 'null')
    if (saved?.path !== route.fullPath) return
    list.value?.scrollTo({ top: saved.listTop })
    window.scrollTo({ top: saved.pageTop })
    sessionStorage.removeItem(scrollKey.value)
  } catch { /* Scroll restoration is optional when storage is disabled. */ }
}

function navigateSearch(keyword: string, selected: string, p: number, size: number, scope = appliedScope.value) {
  const query = { fromCatalog: route.query.fromCatalog, q: keyword || undefined, types: selected || undefined, page: p > 1 ? p : undefined,
    pageSize: size === 10 ? undefined : size, ...scope }
  const target = { name: 'search', query }
  if (router.resolve(target).fullPath === route.fullPath) void runSearch(page.value)
  else void router.push(target)
}

function submitSearch() {
  filterError.value = ''
  if ((from.value && !validDateKey(from.value)) || (to.value && !validDateKey(to.value))
    || (from.value && to.value && from.value > to.value)) {
    filterError.value = '请输入有效的日期范围，开始日期须等于或早于结束日期。'
    return
  }
  navigateSearch(q.value.trim(), type.value, 1, pageSize.value, {
    from: from.value || undefined, to: to.value || undefined, stageId: stageId.value || undefined,
  })
}

function changeType() {
  submitSearch()
}

function onPageChange(payload: { page: number; pageSize: number }) {
  navigateSearch(appliedKeyword.value, appliedType.value, payload.page, payload.pageSize)
}

watch(() => route.fullPath, () => {
  if (route.name !== 'search') return
  q.value = appliedKeyword.value
  type.value = appliedType.value
  from.value = appliedScope.value.from ?? ''
  to.value = appliedScope.value.to ?? ''
  stageId.value = appliedScope.value.stageId ?? ''
  if (from.value || to.value || stageId.value) filtersOpen.value = true
  void runSearch(page.value)
}, { immediate: true })

function splitTextAtKeyword(text: string, keyword: string): string[] {
  if (!keyword) return [text]
  const pattern = keyword.replace(/[.*+?^${}()|[\]\\]/g, '\\$&')
  return text.split(new RegExp(`(${pattern})`, 'gi'))
}

function openSearchResult(item: SearchItem) {
  if (item.type === 'media') {
    void router.push({ name: 'manage-albums', query: { photo: item.id } })
    return
  }
  const target = item.type === 'note'
    ? PATHS.noteEdit(item.id)
    : `/timeline/day/${item.date}/${item.type}/${encodeURIComponent(item.id)}`
  try {
    sessionStorage.setItem(scrollKey.value, JSON.stringify({
      path: route.fullPath, listTop: list.value?.scrollTop ?? 0, pageTop: window.scrollY,
    }))
  } catch { /* The query still restores the search results. */ }
  void router.push({ path: target, query: { fromSearch: route.fullPath } })
}
</script>

<template>
  <div class="app-page search-page scroll-page">
    <CatalogToolHeader title="搜索全部内容" />

    <form @submit.prevent="submitSearch">
      <div class="search-bar">
      <ElInput
        v-model="q"
        size="large"
        clearable
        maxlength="100"
        placeholder="输入标题或正文中的词语"
        aria-label="搜索关键词"
        @clear="submitSearch"
      />
      <ElButton type="primary" size="large" native-type="submit">搜索</ElButton>
      </div>
      <details class="search-scope" :open="filtersOpen" @toggle="filtersOpen = ($event.target as HTMLDetailsElement).open">
        <summary>日期与阶段</summary>
        <div class="search-scope-fields">
          <DateRangeFields v-model:from="from" v-model:to="to" />
          <LifeStageSelect v-if="filtersOpen" v-model="stageId" empty-label="全部阶段" />
          <small v-if="stageId">知识笔记未按人生阶段归类。</small>
        </div>
      </details>
      <p v-if="filterError" class="filter-error" role="alert">{{ filterError }}</p>
    </form>

    <ElRadioGroup v-model="type" class="type-filter" aria-label="搜索内容类型" @change="changeType">
      <ElRadioButton v-for="t in typeOptions" :key="t.value" :value="t.value">{{ t.label }}</ElRadioButton>
    </ElRadioGroup>

    <h2 class="results-heading">{{ appliedKeyword ? '搜索结果' : '按日期浏览' }}<small v-if="!loading && !error">{{ total }} 条</small></h2>
    <AppLoading v-if="loading" text="正在读取记录…" />
    <div v-else-if="error" class="result-empty">
      <AppEmpty text="搜索失败，请稍后重试" />
      <ElButton @click="runSearch(page)">重试</ElButton>
    </div>
    <AppEmpty v-else-if="records.length === 0" :text="appliedKeyword ? '没有找到相关记录' : '还没有这类内容'" />
    <ul v-else ref="list" class="result-list scroll-content" tabindex="0" aria-label="搜索结果">
      <li v-for="item in records" :key="`${item.type}-${item.id}`">
        <button type="button" class="result-hit" @click="openSearchResult(item)">
          <div class="result-line">
            <span v-if="item.type === 'note'" class="note-kind">知识笔记</span>
            <span v-else-if="item.type === 'media'" class="note-kind">照片</span>
            <RecordKind v-else :type="item.type" />
            <span class="result-title"><template v-for="(part, index) in splitTextAtKeyword(item.title || typeLabel[item.type], appliedKeyword)" :key="index"><mark v-if="index % 2">{{ part }}</mark><template v-else>{{ part }}</template></template></span>
            <span class="result-date">{{ item.type === 'note' ? '创建于 ' : '' }}{{ item.date }}</span>
          </div>
          <p class="result-snippet">
            <template v-for="(part, index) in splitTextAtKeyword(item.snippet, appliedKeyword)" :key="index">
              <mark v-if="index % 2">{{ part }}</mark><template v-else>{{ part }}</template>
            </template>
          </p>
        </button>
      </li>
    </ul>

    <AppPagination v-if="!loading && !error && total > 0" :page="page" :page-size="pageSize" :total="total" @change="onPageChange" />
  </div>
</template>

<style scoped>
.search-page {
  max-width: 760px;
}
.search-page { padding-top:clamp(10px,1.6vh,16px); }
.results-heading { display:flex; align-items:baseline; gap:8px; font:600 16px/1.5 var(--font-sans); margin:12px 0 0; }
.results-heading small { color:var(--muted); font:var(--type-meta); }
.search-bar {
  display: flex;
  gap: 10px;
}
.search-bar .el-input {
  flex: 1;
}
.search-scope { margin-top: 10px; }
.search-scope summary { display:flex; align-items:center; width: fit-content; min-height:40px; padding:4px 6px; color: var(--accent-deep); cursor: pointer; }
.search-scope-fields { display: grid; grid-template-columns: 2fr 1fr; gap: 8px; margin-top: 8px; }
.search-scope-fields small { grid-column: 1 / -1; color: var(--muted); }
.filter-error { color: var(--danger); }
@media (max-width: 540px) { .search-scope-fields { grid-template-columns: 1fr; } }
.type-filter {
  margin: 14px 0 4px;
  gap:4px;
}
.type-filter :deep(.el-radio-button .el-radio-button__inner) {
  display:grid; place-items:center; min-height:40px; padding:5px 12px;
  border:1px solid transparent; border-radius:999px; box-shadow:none;
  background:transparent; color:var(--ink-2);
}
.type-filter :deep(.el-radio-button:hover .el-radio-button__inner) { background:var(--bg-soft); }
.type-filter :deep(.el-radio-button.is-active .el-radio-button__inner) {
  background:var(--accent-soft); color:var(--accent-deep); border-color:var(--line); font-weight:600;
}
.type-filter :deep(input:focus-visible + .el-radio-button__inner) { outline:2px solid var(--accent); outline-offset:2px; }
.result-empty {
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 12px;
}
.result-list {
  list-style: none;
  margin: 8px 0 0;
  padding: 0;
  display: flex;
  flex-direction: column;
  gap: 10px;
}
.result-hit {
  width: 100%;
  text-align: left;
  background: var(--surface);
  border: 1px solid var(--line);
  border-radius: var(--radius-card);
  box-shadow: none;
  padding: 12px 14px;
  cursor: pointer;
  transition: border-color var(--dur) ease;
}
.result-hit:hover {
  border-color: var(--accent);
}
.result-line {
  display: flex;
  align-items: center;
  gap: 10px;
}
.note-kind { flex:none; color:var(--ink-2); font:600 12px/1.5 var(--font-sans); }
.result-title {
  color: var(--ink);
  font-size: 14.5px;
  font-weight: 600;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}
.result-date {
  margin-left: auto;
  flex: none;
  font-size: 12px;
  color: var(--muted);
  font-variant-numeric: tabular-nums;
}
.result-snippet {
  overflow-wrap:anywhere;
  margin: 8px 0 0;
  font-size: 13px;
  line-height: 1.6;
  color: var(--ink-2);
}
.result-hit mark {
  background: var(--accent-soft);
  color: var(--accent-deep);
  padding: 0 2px;
  border-radius: 2px;
}
@media (max-width:540px) {
  .result-line { display:grid; grid-template-columns:1fr auto; gap:4px 10px; }
  .result-title { grid-column:1 / -1; grid-row:2; white-space:normal; overflow-wrap:anywhere; }
  .result-date { grid-column:2; grid-row:1; }
}
</style>
