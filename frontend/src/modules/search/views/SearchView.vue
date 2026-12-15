<script setup lang="ts">
import { Calendar, Notebook, Picture } from '@element-plus/icons-vue'
/**
 * 搜索页：跨日记/笔记/学习/事件的关键词检索，支持类型筛选与命中片段高亮。
 */
import { computed, nextTick, onMounted, onScopeDispose, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElButton, ElInput } from 'element-plus'
import { search } from '../api/search.api'
import type { SearchItem, SearchType } from '../api/search.api'
import SearchDateRange from '../components/SearchDateRange.vue'
import LifeStageSelect from '@/modules/life-stage/components/LifeStageSelect.vue'
import { validDateKey } from '@/shared/utils/date'
import AppLoading from '@/shared/components/AppLoading.vue'
import CollectionEmpty from '@/shared/components/CollectionEmpty.vue'
import AppPagination from '@/shared/components/AppPagination.vue'
import RecordKind from '@/shared/components/RecordKind.vue'
import { mediaThumbnailUrl } from '@/shared/utils/media'
import AppDialog from '@/shared/components/AppDialog.vue'
import CatalogToolHeader from '@/shared/components/CatalogToolHeader.vue'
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
const dates = ref<InstanceType<typeof SearchDateRange>>()
const stagePicker = ref<InstanceType<typeof LifeStageSelect>>()
const scopeLabel = computed(() => {
  const { from, to, stageId } = appliedScope.value
  const range = from && to ? from + ' 至 ' + to : from ? from + ' 起' : to ? '截至 ' + to : ''
  return [range, stageId && '已选人生阶段'].filter(Boolean).join(' · ')
})
function resetScope() {
  from.value = to.value = stageId.value = filterError.value = ''
  dates.value?.close()
}
watch([from, to], () => { filterError.value = '' })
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
const hasQuery = computed(() => !!(appliedKeyword.value || appliedType.value || Object.values(appliedScope.value).some(Boolean)))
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

const categoryStrip = ref<HTMLElement>()
const categoryIndex = computed(() => typeOptions.findIndex(option => option.value === type.value))
// 只滚动分类条本身，避免小屏切换时连带移动结果区和页面。
function revealCategory() {
  const strip = categoryStrip.value
  const label = strip?.querySelector('input:checked')?.parentElement
  if (!strip || !label) return
  const start = label.offsetLeft
  const end = start + label.offsetWidth
  if (start < strip.scrollLeft) strip.scrollLeft = start
  else if (end > strip.scrollLeft + strip.clientWidth) strip.scrollLeft = end - strip.clientWidth
}
let resize: ResizeObserver | undefined
onMounted(() => {
  resize = new ResizeObserver(revealCategory)
  if (categoryStrip.value) resize.observe(categoryStrip.value)
})
watch(type, revealCategory, { flush: 'post' })
onScopeDispose(() => resize?.disconnect())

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
    const res = await search({ q: keyword, types: appliedType.value || undefined, ...appliedScope.value, page: p, pageSize: pageSize.value })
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
    const hits = list.value?.querySelectorAll<HTMLButtonElement>('.result-hit')
    Array.from(hits || []).find(hit => hit.dataset.hit === saved.hit)?.focus({ preventScroll: true })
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

function closeFilters() {
  from.value = appliedScope.value.from ?? ''
  to.value = appliedScope.value.to ?? ''
  stageId.value = appliedScope.value.stageId ?? ''
  filterError.value = ''
  filtersOpen.value = false
}

function submitSearch() {
  filterError.value = ''
  if ((from.value && !validDateKey(from.value)) || (to.value && !validDateKey(to.value))
    || (from.value && to.value && from.value > to.value)) {
    filterError.value = '请输入有效的日期范围，开始日期须等于或早于结束日期。'
    return
  }
  filtersOpen.value = false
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
  if (route.name !== 'search') {
    requestVersion++
    return
  }
  q.value = appliedKeyword.value
  type.value = appliedType.value
  from.value = appliedScope.value.from ?? ''
  to.value = appliedScope.value.to ?? ''
  stageId.value = appliedScope.value.stageId ?? ''
  filterError.value = ''
  filtersOpen.value = false
  void runSearch(page.value)
}, { immediate: true })

function splitTextAtKeyword(text: string, keyword: string): string[] {
  if (!keyword) return [text]
  const pattern = keyword.replace(/[.*+?^${}()|[\]\\]/g, '\\$&')
  return text.split(new RegExp(`(${pattern})`, 'gi'))
}

function openSearchResult(item: SearchItem) {
  try {
    sessionStorage.setItem(scrollKey.value, JSON.stringify({
      path: router.resolve({ path: route.path, query: route.query }).fullPath, hit: item.type + '-' + item.id, listTop: list.value?.scrollTop ?? 0, pageTop: window.scrollY,
    }))
  } catch { /* The query still restores the search results. */ }
  const fromSearch = route.fullPath
  if (item.type === 'media') {
    void router.push({ name: 'manage-albums', query: { photo: item.id, fromSearch } })
    return
  }
  const target = item.type === 'note'
    ? PATHS.noteRead(item.id)
    : `/timeline/day/${item.date}/${item.type}/${encodeURIComponent(item.id)}`
  void router.push({ path: target, query: { fromSearch } })
}
</script>

<template>
  <div class="app-page search-page scroll-page">
    <CatalogToolHeader title="搜索" />

    <form @submit.prevent="submitSearch">
      <div class="search-bar">
      <ElInput
        v-model="q"
        size="large"
        clearable
        maxlength="100"
        :placeholder="type === 'media' ? '文件名或描述' : '标题或正文'"
        aria-label="搜索关键词"
        @clear="submitSearch"
      />
      <button type="button" class="quiet-button scope-trigger" :class="{ active: !!scopeLabel }" :title="scopeLabel" @click="filtersOpen = true">
        {{ scopeLabel ? '已筛选' : '日期与阶段' }}
      </button>
      <ElButton type="primary" size="large" native-type="submit">搜索</ElButton>
      </div>
    </form>
    <p v-if="scopeLabel" class="scope-caption">{{ scopeLabel }}</p>
    <AppDialog :icon="Calendar" :visible="filtersOpen" width="480px" title="日期与阶段" @close="closeFilters">
      <form id="search-scope" @submit.prevent="submitSearch">
        <div class="scope-fields">
          <SearchDateRange ref="dates" @collapsed="stagePicker?.reposition()" v-model:from="from" v-model:to="to" />
          <LifeStageSelect v-if="filtersOpen" ref="stagePicker" themed @open="dates?.close()" v-model="stageId" empty-label="全部阶段" />
          <small v-if="stageId">知识笔记和照片未按人生阶段归类。</small>
          <p v-if="filterError" class="filter-error" role="alert">{{ filterError }}</p>
        </div>
      </form>
      <template #footer>
        <button type="button" class="quiet-button" @click="resetScope">重置</button>
        <button type="submit" form="search-scope" class="primary-link">应用筛选</button>
      </template>
    </AppDialog>

    <div ref="categoryStrip" class="type-filter" :style="{ '--category-index': categoryIndex }" role="radiogroup" aria-label="搜索内容类型">
      <label v-for="t in typeOptions" :key="t.value">
        <input v-model="type" type="radio" name="searchType" :value="t.value" @change="changeType">
        <span>{{ t.label }}</span>
      </label>
      <i class="category-line" aria-hidden="true" />
    </div>

    <h2 class="results-heading" aria-live="polite">{{ appliedKeyword ? '搜索结果' : '按日期浏览' }}<small v-if="!loading && !error">{{ total }} 条</small></h2>
    <AppLoading v-if="loading" text="正在读取记录…" />
    <div v-else-if="error" class="result-empty">
      <p role="alert">搜索失败，请稍后重试</p>
      <ElButton @click="runSearch(page)">重试</ElButton>
    </div>
    <CollectionEmpty v-else-if="!records.length && hasQuery" filtered
      :title="appliedKeyword ? '没有找到「' + appliedKeyword + '」相关的记录' : '没有符合条件的记录'"
      description="换个关键词，或清除筛选查看全部内容。" action="清除筛选"
      @action="navigateSearch('', '', 1, pageSize, { from: undefined, to: undefined, stageId: undefined })" />
    <CollectionEmpty v-else-if="!records.length" title="年鉴里还没有记录"
      description="写下第一篇日记，以后可以在这里找到它。" action="写日记" @action="router.push({ name: 'library-new' })" />
    <ul v-else ref="list" class="result-list scroll-content" tabindex="0" aria-label="搜索结果">
      <li v-for="item in records" :key="`${item.type}-${item.id}`">
        <button type="button" class="result-hit reading-row" :data-hit="item.type + '-' + item.id" @click="openSearchResult(item)">
          <img v-if="item.coverMediaId || item.type === 'media'" class="hit-photo"
            :src="mediaThumbnailUrl(item.coverMediaId || item.id)" alt="" loading="lazy">
          <div class="result-line">
            <span v-if="item.type === 'note'" class="note-kind"><Notebook aria-hidden="true" />知识笔记</span>
            <span v-else-if="item.type === 'media'" class="note-kind"><Picture aria-hidden="true" />照片</span>
            <RecordKind v-else :type="item.type" />
            <span class="result-title"><template v-for="(part, index) in splitTextAtKeyword(item.title || typeLabel[item.type], appliedKeyword)" :key="index"><mark v-if="index % 2">{{ part }}</mark><template v-else>{{ part }}</template></template></span>
            <span class="result-date">{{ item.type === 'note' ? '创建于 ' : '' }}{{ item.date }}</span>
          </div>
          <p v-if="item.snippet && item.snippet.trim() !== item.title" class="result-snippet">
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
  max-width: 1020px;
  padding-top:clamp(10px,1.6vh,16px);
}
.results-heading { display:flex; align-items:baseline; gap:8px; font:600 16px/1.5 var(--font-sans); margin:12px 0 0; }
.results-heading small { color:var(--muted); font:var(--type-meta); }
.search-bar {
  display: flex;
  gap: 10px;
}
.search-bar .el-input {
  flex: 1;
}
.scope-fields { display:grid; gap:18px; padding:4px; }
.scope-caption { color:var(--muted); font:var(--type-meta); margin:8px 0 0; }
.scope-trigger.active { color:var(--accent-deep); border-color:var(--accent); background:color-mix(in srgb,var(--accent) 9%,transparent); }
.scope-fields small { color:var(--muted); }
.filter-error { color: var(--danger); }
.scope-trigger:not(:disabled):hover { background:color-mix(in srgb,var(--accent) 10%,var(--surface)); }
.type-filter {
  --slot:clamp(50px,15vw,64px);
  position:relative; display:flex; overflow-x:auto; scrollbar-width:none; margin:14px 0 4px;
}
.type-filter label { position:relative; flex:0 0 var(--slot); }
.type-filter input { position:absolute; inset:0; margin:0; width:100%; height:100%; opacity:0; cursor:pointer; }
.type-filter span {
  display:grid; place-items:center; height:44px; border-radius:10px; color:var(--ink-2);
  font-size:15px; transition:color .17s, background-color .17s;
}
@media (hover:hover) {
  .type-filter label:hover span { color:var(--accent-deep); background:color-mix(in srgb,var(--accent) 5%,transparent); }
}
.type-filter :checked + span { color:var(--accent-deep); font-weight:650; }
.type-filter input:focus-visible + span { outline:2px solid var(--accent); outline-offset:-2px; }
.category-line {
  position:absolute; bottom:0; left:calc(var(--slot) / 2 - 15px);
  width:30px; height:3px; border-radius:3px; background:var(--accent);
  transform:translateX(calc(var(--category-index) * var(--slot))); pointer-events:none;
}
:global(:root:not(.reduce-motion) .search-page .category-line) { transition:transform .2s var(--ease); }
.result-empty {
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 12px;
}
.result-list {
  --inset:clamp(12px,1vw,16px);
  margin-top:12px; padding:0 clamp(18px,2vw,30px); background:var(--surface);
  border:1px solid var(--line); border-radius:var(--radius-card); box-shadow:var(--shadow-card);
}
.result-list li { padding:5px 0; }
.result-list li + li { border-top:1px solid var(--line); }
.result-hit {
  display:grid; grid-template-columns:minmax(0,1fr) auto; text-align:left; align-items:start;
  margin-inline:calc(-1 * var(--inset)); padding:15px var(--inset); border:0;
  width:calc(100% + 2 * var(--inset));
}
.result-hit :is(.result-line,.result-snippet) { grid-column:1; }
.result-line { display:grid; grid-template-columns:minmax(0,1fr) auto; gap:6px 12px; }
.result-line .result-title { grid-row:2; grid-column:1/-1; font:600 19px/1.5 var(--font-serif); }
.hit-photo { grid-column:2; grid-row:1/3; align-self:center; width:120px; aspect-ratio:1.5; object-fit:cover; margin-left:20px; border-radius:12px; }
.note-kind svg { width:16px; height:16px; }
.note-kind { display:inline-flex; align-items:center; gap:4px; color:var(--ink-2); font:600 12px/1.5 var(--font-sans); }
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
  display:-webkit-box; -webkit-line-clamp:2; -webkit-box-orient:vertical;
  overflow:hidden; overflow-wrap:anywhere;
  margin: 8px 0 0;
  font-size: 13px;
  line-height: 1.6;
  color: var(--ink-2);
}
.result-hit mark {
  background:color-mix(in srgb,var(--warm) 14%,transparent);
  color:color-mix(in srgb,var(--warm) 65%,var(--ink));
  padding: 0 2px;
  border-radius: 2px;
}
@media (max-width:540px) {
  .result-line { display:grid; grid-template-columns:minmax(0,1fr) auto; gap:4px 5px; }
  .result-title { grid-column:1 / -1; grid-row:2; display:-webkit-box; -webkit-line-clamp:2; -webkit-box-orient:vertical; white-space:normal; overflow-wrap:anywhere; }
  .result-date { grid-column:2; grid-row:1; }
}
@media(max-width:600px) {
  .hit-photo { width:clamp(64px,20vw,88px); aspect-ratio:1.15; margin-left:10px; }
  .search-bar { gap:6px; }
  .search-bar :is(.quiet-button,.el-button) { padding-inline:10px; }
  .search-bar .el-input { min-width:0; }
  .result-line .result-title { font-size:17px; }
}
@media(max-width:360px) {
  .result-hit:has(.hit-photo) .result-date { grid-column:1; grid-row:2; margin-left:0; }
  .result-hit:has(.hit-photo) .result-title { grid-row:3; }
}
</style>
