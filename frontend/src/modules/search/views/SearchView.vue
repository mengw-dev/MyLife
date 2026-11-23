<script setup lang="ts">
/**
 * 搜索页：跨日记/笔记/学习/事件的关键词检索，支持类型筛选与命中片段高亮。
 */
import { computed, nextTick, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElButton, ElInput, ElRadioButton, ElRadioGroup } from 'element-plus'
import { search } from '../api/search.api'
import type { SearchItem, SearchType } from '../api/search.api'
import AppLoading from '@/shared/components/AppLoading.vue'
import AppEmpty from '@/shared/components/AppEmpty.vue'
import AppPagination from '@/shared/components/AppPagination.vue'
import { PATHS } from '@/shared/constants/paths'
import { useAuthStore } from '@/stores/auth'

const router = useRouter()
const route = useRoute()
const auth = useAuthStore()

const q = ref('')
const type = ref<'' | SearchType>('')
function parsePositivePageNumber(value: unknown, fallback: number, max: number) {
  const number = typeof value === 'string' ? Number(value) : NaN
  return Number.isInteger(number) && number >= 1 && number <= max ? number : fallback
}
const page = computed(() => parsePositivePageNumber(route.query.page, 1, 2147483647))
const pageSize = computed(() => parsePositivePageNumber(route.query.pageSize, 10, 100))
const list = ref<HTMLUListElement>()
const scrollKey = computed(() => 'mylife.searchPosition.' + auth.user?.id)
const records = ref<SearchItem[]>([])
const total = ref(0)
const loading = ref(false)
const error = ref(false)
const appliedKeyword = computed(() => typeof route.query.q === 'string' ? route.query.q.trim().slice(0, 100) : '')
const appliedType = computed(() => typeOptions.find(option => option.value === route.query.types)?.value || '')
let requestVersion = 0

const typeOptions: Array<{ label: string; value: '' | SearchType }> = [
  { label: '全部', value: '' },
  { label: '日记', value: 'diary' },
  { label: '笔记', value: 'note' },
  { label: '学习', value: 'study' },
  { label: '事件', value: 'event' },
]

const typeLabel: Record<SearchType, string> = {
  diary: '日记',
  note: '笔记',
  study: '学习',
  event: '事件',
}

async function runSearch(p: number) {
  const version = ++requestVersion
  const keyword = appliedKeyword.value
  if (!keyword) {
    loading.value = false
    error.value = false
    records.value = []
    total.value = 0
    return
  }
  loading.value = true
  error.value = false
  try {
    const res = await search({ q: keyword, types: appliedType.value || undefined, page: p, pageSize: pageSize.value })
    if (version !== requestVersion) return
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

function navigateSearch(keyword: string, selected: string, p: number, size: number) {
  const query = { q: keyword || undefined, types: selected || undefined, page: p > 1 ? p : undefined,
    pageSize: size === 10 ? undefined : size }
  const target = { name: 'search', query }
  if (router.resolve(target).fullPath === route.fullPath) void runSearch(page.value)
  else void router.push(target)
}

function submitSearch() {
  navigateSearch(q.value.trim(), type.value, 1, pageSize.value)
}

function changeType() {
  navigateSearch(appliedKeyword.value, type.value, 1, pageSize.value)
}

function onPageChange(payload: { page: number; pageSize: number }) {
  navigateSearch(appliedKeyword.value, appliedType.value, payload.page, payload.pageSize)
}

watch(() => route.fullPath, () => {
  if (route.name !== 'search') return
  q.value = appliedKeyword.value
  type.value = appliedType.value
  void runSearch(page.value)
}, { immediate: true })

function splitTextAtKeyword(text: string, keyword: string): string[] {
  if (!keyword) return [text]
  const pattern = keyword.replace(/[.*+?^${}()|[\]\\]/g, '\\$&')
  return text.split(new RegExp(`(${pattern})`, 'gi'))
}

function openSearchResult(item: SearchItem) {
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
    <header class="page-head">
      <div>
        <h1 class="page-title">搜索</h1>
        <p class="page-sub">在日记、笔记、学习记录与重要事件中查找</p>
      </div>
    </header>

    <form class="search-bar" @submit.prevent="submitSearch">
      <ElInput
        v-model="q"
        size="large"
        clearable
        maxlength="100"
        placeholder="输入关键词，例如：线程池、毕业、索引…"
        aria-label="搜索关键词"
        @clear="submitSearch"
      />
      <ElButton type="primary" size="large" native-type="submit">搜索</ElButton>
    </form>

    <ElRadioGroup v-model="type" class="type-filter" @change="changeType">
      <ElRadioButton v-for="t in typeOptions" :key="t.value" :value="t.value">{{ t.label }}</ElRadioButton>
    </ElRadioGroup>

    <AppEmpty v-if="!appliedKeyword && !loading" text="输入关键词，开始搜索你的人生记录" />
    <AppLoading v-else-if="loading" text="正在检索…" />
    <div v-else-if="error" class="result-empty">
      <AppEmpty text="搜索失败，请稍后重试" />
      <ElButton @click="runSearch(page)">重试</ElButton>
    </div>
    <AppEmpty v-else-if="records.length === 0" text="没有找到相关记录" />
    <ul v-else ref="list" class="result-list scroll-content" tabindex="0" aria-label="搜索结果">
      <li v-for="item in records" :key="`${item.type}-${item.id}`">
        <button type="button" class="result-hit" @click="openSearchResult(item)">
          <div class="result-line">
            <span class="result-tag" :class="`tag-${item.type}`">{{ typeLabel[item.type] }}</span>
            <span class="result-title">{{ item.title || typeLabel[item.type] }}</span>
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
.search-page .page-head { border-bottom:1px solid var(--line); padding-bottom:16px; }
.search-bar {
  display: flex;
  gap: 10px;
}
.search-bar .el-input {
  flex: 1;
}
.type-filter {
  margin: 14px 0 4px;
}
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
  padding: 14px 16px;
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
.result-tag {
  flex: none;
  font-size: 11px;
  padding: 1px 8px;
  border-radius: 999px;
  color: var(--ink);
}
.tag-diary { background:var(--bg-soft); }
.tag-note { background:var(--accent-soft); }
.tag-study { background:var(--accent-soft); }
.tag-event { background:var(--bg-soft); }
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
  margin: 8px 0 0;
  font-size: 13px;
  line-height: 1.6;
  color: var(--ink-2);
}
.result-snippet :deep(mark) {
  background: var(--accent-soft);
  color: var(--accent-deep);
  padding: 0 2px;
  border-radius: 2px;
}
</style>
