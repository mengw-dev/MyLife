<script setup lang="ts">
import { focusReadingRow } from '@/modules/yearbook/turnState'
import { Calendar, Notebook, Picture, Search } from '@element-plus/icons-vue'
/**
 * 搜索页：跨日记/笔记/学习/事件的关键词检索，支持类型筛选与命中片段高亮。
 */
import { computed, nextTick, onMounted, onScopeDispose, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElButton, ElInput } from 'element-plus'
import { search } from '../api/search.api'
import type { SearchItem, SearchType } from '../api/search.api'
import IndexPager from '@/modules/yearbook/components/IndexPager.vue'
import { useIndexPages, useWideIndex } from '@/modules/yearbook/indexLeaves'
import { usePageIndex } from '@/modules/yearbook/pageIndex'
import DayContents from '@/modules/yearbook/components/DayContents.vue'
import ReadingMode from '@/modules/yearbook/components/ReadingMode.vue'
import { useSearchMode } from '../composables/useSearchMode'
import IndexPhoto from '../components/IndexPhoto.vue'
import { readScope } from '../scope'
import SearchDateRange from '../components/SearchDateRange.vue'
import LifeStageSelect from '@/modules/life-stage/components/LifeStageSelect.vue'
import { findSearchPage } from '../composables/findSearchPage'
import { ApiError } from '@/shared/api/http'
import { todayKey, validDateKey } from '@/shared/utils/date'
import AppLoading from '@/shared/components/AppLoading.vue'
import CollectionEmpty from '@/shared/components/CollectionEmpty.vue'
import AppPagination from '@/shared/components/AppPagination.vue'
import RecordKind from '@/shared/components/RecordKind.vue'
import { mediaThumbnailUrl, trialIllustrationUrl } from '@/shared/utils/media'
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
// 旧版分页链接省略了每页 10 条的参数，翻回旧链接时保留原范围。
const pageSize = computed(() => readPageNumber(route.query.pageSize, page.value > 1 ? 10 : 20, 100))
const list = ref<HTMLElement>()
const wideIndex = useWideIndex()
const { asIndex, changeMode } = useSearchMode(list, position => reveal(position))
const { pageOf, error: pageError, retry: retryPages } = usePageIndex(undefined, () => asIndex.value)
const photo = ref<SearchItem>()
function imageFor(item: SearchItem) {
  if (item.coverMediaId || item.type === 'media') return mediaThumbnailUrl(item.coverMediaId || item.id)
  return trialIllustrationUrl(item.illustrationId, 'small') || undefined
}
// 同日的照片仍是独立命中，可单独打开。紧随正文时压缩排版，不按标题推断归属。
function compactPhoto(item: SearchItem, position: number) {
  const previous = records.value[position - 1]
  return item.type === 'media' && previous?.date === item.date && previous.type !== 'media'
}

function resultImage(item: SearchItem, position: number) {
  const next = records.value[position + 1]
  // 展开后把缩略图留给照片条目，正文仍按原有日期和页码打开。
  if (expanded.value.has(item.date) && next && compactPhoto(next, position + 1)) return
  return imageFor(item)
}

function bookPage(item: SearchItem) {
  return item.type === 'media' || item.type === 'note' ? 0 : pageOf(item.date)
}
const scrollKey = computed(() => 'mylife.searchPosition.' + auth.user?.id)
const records = ref<SearchItem[]>([])
// 只合并当前批次中属于同一天的命中，不合并按创建日期显示的独立笔记。
const expanded = ref(new Set<string>())
watch(records, () => { expanded.value.clear() }, { flush: 'sync' })
const dayGroups = computed(() => {
  const groups = new Map<string, SearchItem[]>()
  for (const row of records.value) {
    if (row.type === 'note') continue
    const items = groups.get(row.date) ?? []
    items.push(row)
    groups.set(row.date, items)
  }
  return groups
})
function dayRows(item: SearchItem) {
  return item.type === 'note' ? [item] : dayGroups.value.get(item.date) ?? []
}
const folios = computed(() => {
  return records.value.map(item => {
    if (!asIndex.value || dayRows(item)[0] !== item) return 0
    return dayRows(item).map(bookPage).find(Boolean) ?? 0
  })
})
const notice = ref('')
const total = ref(0)
const loading = ref(false)
const error = ref(false)
const appliedKeyword = computed(() => typeof route.query.q === 'string' ? route.query.q.trim().slice(0, 200) : '')
const { spread: leaves, style: indexStyle, first, end, reveal, turnTo } = useIndexPages(
  list, records, asIndex, wideIndex, item => dayRows(item)[0] === item || expanded.value.has(item.date), appliedKeyword,
)
function toggleDate(item: SearchItem) {
  reveal(records.value.indexOf(item))
  if (expanded.value.has(item.date)) expanded.value.delete(item.date)
  else expanded.value.add(item.date)
}
// A single server page can occupy several spreads. Keep the position on its history entry.
function showPosition(index: number, exact: boolean, turning = false) {
  const item = records.value[index]
  if (!item) return
  if (exact && dayRows(item)[0] !== item) expanded.value.add(item.date)
  if (turning && (index < first.value || index >= end.value)) turnTo(index)
  else reveal(index)
  if (exact) void nextTick(() => {
    const row = list.value?.querySelector<HTMLButtonElement>(`[data-position="${index}"]`)
    if (row) {
      focusReadingRow(row)
      row.scrollIntoView({ block: 'nearest' })
    }
  })
}

function turnResults(position: number, exact = false) {
  if (loading.value) return
  const target = Math.floor(position / pageSize.value) + 1
  const searchPosition = { index: position % pageSize.value, exact, owner: auth.user?.id }
  if (target !== page.value) {
    navigateSearch(appliedKeyword.value, appliedType.value, target, pageSize.value, appliedScope.value, searchPosition)
    return
  }
  window.history.replaceState({ ...window.history.state, searchPosition }, '')
  showPosition(searchPosition.index, exact, true)
}

const pager = computed<{ page: number; size: number; first: number; end: number; total: number } | undefined>(previous => {
  if (loading.value) return previous
  if (error.value || !records.value.length) return
  return { page: page.value, size: pageSize.value, first: first.value, end: end.value, total: total.value }
})
const appliedType = computed(() => typeOptions.find(option => option.value === route.query.types)?.value || '')
const appliedScope = computed(() => readScope(route.query))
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

const startEntry = computed(() => {
  if (appliedKeyword.value || Object.values(appliedScope.value).some(Boolean)) return
  const createDate = { createDate: todayKey() }
  switch (appliedType.value) {
    case 'diary': return { label: '写日记', to: { name: 'library-new', query: { back: route.fullPath } } }
    case 'note': return { label: '写笔记', to: PATHS.noteNew }
    case 'study': return { label: '记下学习', to: { path: PATHS.studyRecords, query: createDate } }
    case 'event': return { label: '记录事件', to: { path: PATHS.events, query: createDate } }
    case 'media': return { label: '前往相册', to: PATHS.albums }
    default: return undefined
  }
})

async function runSearch(p: number) {
  const version = ++requestVersion
  const keyword = appliedKeyword.value
  loading.value = true
  error.value = false
  notice.value = ''
  try {
    const res = await search({ q: keyword, types: appliedType.value || undefined, ...appliedScope.value, page: p, pageSize: pageSize.value })
    if (version !== requestVersion) return
    const lastPage = Math.max(1, res.pages)
    if (p > lastPage) {
      await replacePage(lastPage)
      return
    }
    records.value = res.records
    total.value = res.total
    const position = window.history.state?.searchPosition
    if (asIndex.value && position && position.owner === auth.user?.id) showPosition(position.index, position.exact)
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
    const [kind, id] = String(saved.hit).split('-')
    if (!records.value.some(item => item.type + '-' + item.id === saved.hit)) {
      let target: number | undefined
      try {
        target = await findSearchPage(kind, id, saved.date, {
          q: keyword, types: appliedType.value || undefined, ...appliedScope.value, pageSize: pageSize.value,
        }, () => version === requestVersion)
      } catch (cause) {
        if (version !== requestVersion) return
        notice.value = cause instanceof ApiError && cause.status === 404
          ? '这篇记录已移除，原搜索条件仍保留。' : '暂时无法恢复所选记录，原搜索条件仍保留。'
      }
      if (version !== requestVersion) return
      if (target && target !== p && !saved.relocated) {
        await replacePage(target, true)
        return
      }
      notice.value ||= '这条内容已不在当前结果中，原搜索条件仍保留。'
    }
    const selected = records.value.find(item => item.type + '-' + item.id === saved.hit)
    if (selected) {
      if (dayRows(selected)[0] !== selected) expanded.value.add(selected.date)
      reveal(records.value.indexOf(selected))
      await nextTick()
      if (version !== requestVersion) return
    }
    list.value?.scrollTo({ top: saved.listTop })
    window.scrollTo({ top: saved.pageTop })
    const hits = list.value?.querySelectorAll<HTMLButtonElement>('.result-hit')
    const row = Array.from(hits || []).find(hit => hit.dataset.hit === saved.hit)
    if (row) {
      focusReadingRow(row)
      if (saved.relocated || records.value.find(item => item.type === kind && item.id === id)?.date !== saved.date) {
        row.scrollIntoView({ block: 'nearest' })
      }
    }
    sessionStorage.removeItem(scrollKey.value)
  } catch { /* Scroll restoration is optional when storage is disabled. */ }
}

async function replacePage(p: number, relocated = false) {
  const target = { name: 'search', query: { ...route.query, pageSize: pageSize.value, page: p > 1 ? p : undefined },
    state: { libraryOrigin: window.history.state?.libraryOrigin } }
  try {
    const saved = JSON.parse(sessionStorage.getItem(scrollKey.value) || 'null')
    if (saved?.path === route.fullPath) sessionStorage.setItem(scrollKey.value, JSON.stringify({
      ...saved, relocated, path: router.resolve(target).fullPath,
    }))
  } catch { /* 不依赖存储完成分页。 */ }
  await router.replace(target)
}

function navigateSearch(keyword: string, selected: string, p: number, size: number,
  scope = appliedScope.value, searchPosition?: { index: number; exact: boolean; owner?: string }) {
  const query = { fromCatalog: route.query.fromCatalog, q: keyword || undefined, types: selected || undefined, page: p > 1 ? p : undefined,
    pageSize: p === 1 && size === 20 ? undefined : size, ...scope }
  const libraryOrigin = window.history.state?.libraryOrigin
  const target = { name: 'search', query, state: { libraryOrigin, searchPosition } }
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

watch([() => route.fullPath, () => auth.generation], () => {
  if (route.name !== 'search') {
    requestVersion++
    return
  }
  photo.value = undefined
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

// 照片的命中片段可能是文件名。命中文件名时保留原文，便于核对搜索词。
function displayTitle(item: SearchItem) {
  const title = item.title?.trim() || typeLabel[item.type]
  if (item.type !== 'media') return title
  if (appliedKeyword.value && title.toLowerCase().includes(appliedKeyword.value.toLowerCase())) return title
  return item.snippet?.trim() || title.replace(/\.(?:jpe?g|png|webp|gif)$/i, '') || title
}

function readPage(entry: Pick<SearchItem, 'type' | 'id' | 'date'>) {
  const query = { back: route.fullPath, source: 'search', focusType: entry.type, focusId: entry.id }
  void router.push({ name: 'timeline-day', params: { date: entry.date }, query })
}

function openSearchResult(item: SearchItem, album = false) {
  try {
    sessionStorage.setItem(scrollKey.value, JSON.stringify({
      path: router.resolve({ path: route.path, query: route.query }).fullPath, hit: item.type + '-' + item.id, date: item.date, listTop: list.value?.scrollTop ?? 0, pageTop: window.scrollY,
    }))
  } catch { /* The query still restores the search results. */ }
  const fromSearch = route.fullPath
  if (item.type === 'media') {
    if (album) void router.push({ name: 'manage-albums', query: { photo: item.id, fromSearch } })
    else photo.value = item
  } else if (item.type === 'note') {
    void router.push({ path: PATHS.noteRead(item.id), query: { fromSearch } })
  } else {
    readPage(item)
  }
}
</script>

<template>
  <div class="search-page" :class="asIndex ? 'yearbook-frame' : 'app-page scroll-page'">
    <CatalogToolHeader :title="asIndex ? '年鉴索引' : '搜索年鉴'">
      <div id="search-tools" v-show="asIndex && wideIndex"></div>
      <ReadingMode :model-value="asIndex" label="搜索" @update:model-value="changeMode" />
    </CatalogToolHeader>
    <IndexPhoto v-if="photo" :item="photo" :page-of="pageOf" @close="photo = undefined" @read="readPage" @album="openSearchResult(photo, true)" />

    <div :class="asIndex ? 'yearbook-spread yearbook-index search-paper' : 'search-body'"
      :data-book-index="asIndex ? 'search' : undefined" :data-printing="asIndex && loading || undefined">
      <Teleport defer to="#search-tools" :disabled="!asIndex || !wideIndex">
        <div :class="asIndex ? 'index-tools' : 'search-controls'">
          <form @submit.prevent="submitSearch">
            <div class="search-bar">
              <ElInput
                v-model="q"
                :prefix-icon="Search"
                size="large"
                clearable
                maxlength="200"
                :placeholder="asIndex && !type ? '搜索年鉴' : !type ? '搜索日记、笔记、学习、事件和照片' : type === 'media' ? '文件名或描述' : type === 'note' ? '搜索知识笔记的标题或正文' : '搜索标题或正文'"
                aria-label="搜索关键词"
                @clear="submitSearch"
              />
              <button type="button" class="quiet-button scope-trigger" :class="{ active: !!scopeLabel }" :title="scopeLabel" @click="filtersOpen = true">
                {{ scopeLabel ? '已筛选' : '日期与阶段' }}
              </button>
              <ElButton type="primary" size="large" native-type="submit">搜索</ElButton>
            </div>
          </form>
          <AppDialog :icon="Calendar" :visible="filtersOpen" width="480px" title="日期与阶段" @close="closeFilters">
            <form id="search-scope" @submit.prevent="submitSearch">
              <div class="scope-fields">
                <SearchDateRange ref="dates" @collapsed="stagePicker?.reposition()" v-model:from="from" v-model:to="to" />
                <LifeStageSelect v-if="filtersOpen" ref="stagePicker" @open="dates?.close()" v-model="stageId" empty-label="全部阶段" />
                <small>人生阶段筛选只适用于日记、学习和事件。</small>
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
              <input v-model="type" type="radio" :aria-label="t.value === 'note' ? '知识笔记' : t.label" name="searchType" :value="t.value" @change="changeType">
              <span>{{ t.label }}</span>
            </label>
            <i class="category-line" aria-hidden="true" />
          </div>
        </div>
      </Teleport>
      <div class="search-results">
        <p v-if="scopeLabel" class="scope-caption">{{ scopeLabel }}</p>
        <div class="results-bar">
          <h2 class="results-heading" aria-live="polite">
            {{ appliedKeyword ? '搜索结果' : '按日期翻阅' }}<small v-if="!loading && !error">{{ total }} 条</small>
          </h2>
          <button v-if="asIndex && pageError" type="button" class="quiet-button index-retry" @click="retryPages">重试读取书页</button>
        </div>
        <p v-if="notice" role="status" class="scope-caption">{{ notice }}</p>
        <AppLoading v-if="loading" text="正在读取记录…" />
        <div v-else-if="error" class="result-empty">
          <p role="alert">搜索失败，请稍后重试</p>
          <ElButton @click="runSearch(page)">重试</ElButton>
        </div>
        <CollectionEmpty v-else-if="!records.length && appliedType === 'note' && !appliedKeyword && !scopeLabel"
          compact title="还没有知识笔记" description="笔记用来整理知识和想法。学习记录可以关联笔记，记下每次学习的体会。"
          action="写第一篇笔记" @action="router.push(PATHS.noteNew)" />
        <CollectionEmpty v-else-if="!records.length && appliedType && startEntry"
          :title="'还没有' + typeLabel[appliedType]" description="添加后就能在这里找到它。"
          :action="startEntry.label" @action="router.push(startEntry!.to)" />
        <CollectionEmpty v-else-if="!records.length && hasQuery" compact filtered
          :title="appliedKeyword ? '没有找到「' + appliedKeyword + '」相关的记录' : '没有符合条件的记录'"
          description="换个关键词，或清除筛选查看全部内容。" action="清除筛选"
          @action="navigateSearch('', '', 1, pageSize, { from: undefined, to: undefined, stageId: undefined })" />
        <CollectionEmpty v-else-if="!records.length" compact title="年鉴里还没有记录"
          description="写下第一篇日记，以后可以在这里找到它。" action="写日记" @action="router.push({ name: 'library-new', query: { back: route.fullPath } })" />
        <div v-else ref="list" :style="indexStyle" class="result-container scroll-content" role="region" aria-label="搜索结果" tabindex="0"
          :class="{ indexed: asIndex, 'index-scroll': asIndex, 'index-leaves': asIndex, 'book-paper': !asIndex }">
          <ul v-for="leaf in leaves" :key="leaf.start" :class="asIndex ? 'index-leaf' : 'result-list'">
            <li v-for="(item, position) in leaf.rows" v-show="dayRows(item)[0] === item || expanded.has(item.date)" :key="`${item.type}-${item.id}`">
              <h3 v-if="asIndex && item.date.slice(0, 7) !== leaf.rows[position - 1]?.date.slice(0, 7)" class="month-heading">
                {{ item.date.slice(0, 4) }} 年 {{ Number(item.date.slice(5, 7)) }} 月
              </h3>
              <div class="hit-row">
                <button type="button" class="result-hit reading-row" :data-position="leaf.start + position" :data-hit="item.type + '-' + item.id" @click="openSearchResult(item)">
                  <time :datetime="item.date" :class="{ compact: !asIndex }" class="day-number" :aria-label="item.date">
                    <strong>{{ asIndex ? item.date.slice(8) : item.date.slice(5) }}</strong><span>{{ !asIndex ? item.date.slice(0,4) : item.type === 'note' ? '创建' : '日' }}</span>
                  </time>
                  <img v-if="resultImage(item, leaf.start + position)" class="hit-photo"
                    :src="resultImage(item, leaf.start + position)" alt="" loading="lazy">
                  <div class="result-line">
                    <span v-if="item.type === 'note'" class="note-kind"><Notebook aria-hidden="true" />知识笔记</span>
                    <span v-else-if="item.type === 'media'" class="note-kind"><Picture aria-hidden="true" />照片</span>
                    <RecordKind v-else :type="item.type" />
                    <span class="result-title" :title="displayTitle(item)"><template v-for="(part, index) in splitTextAtKeyword(displayTitle(item), appliedKeyword)" :key="index"><mark v-if="index % 2">{{ part }}</mark><template v-else>{{ part }}</template></template></span>
                  </div>
                  <p v-if="item.snippet && item.snippet.trim() !== displayTitle(item) && (!asIndex || appliedKeyword)" class="result-snippet">
                    <template v-for="(part, index) in splitTextAtKeyword(item.snippet, appliedKeyword)" :key="index">
                      <mark v-if="index % 2">{{ part }}</mark><template v-else>{{ part }}</template>
                    </template>
                  </p>
                </button>
                <DayContents v-if="dayRows(item)[0] === item" :date="item.date" :rows="dayRows(item)"
                  :expanded="expanded.has(item.date)" @toggle="toggleDate(item)" />
                <span v-if="folios[leaf.start + position]" class="folio" :aria-label="'年鉴第 ' + folios[leaf.start + position] + ' 页'">{{ folios[leaf.start + position] }}<small> 页</small></span>
              </div>
            </li>
          </ul>
        </div>
      </div>
    </div>
    <IndexPager v-if="asIndex && pager" :inert="loading" :offset="(pager.page - 1) * pager.size"
      :first="pager.first" :end="pager.end" :total="pager.total" @go="turnResults" />
    <AppPagination reading v-else-if="!asIndex && pager" :inert="loading" :page="pager.page" :page-size="pager.size" :total="pager.total" @change="onPageChange" />
  </div>
</template>

<style scoped>
.search-page:not(.yearbook-frame) {
  max-width: 1100px;
  padding-top:clamp(10px,1.6vh,16px);
}
.search-page :deep(.collection-empty.compact) { padding-block:clamp(14px,4vh,38px); gap:6px; }
.search-page :deep(.collection-empty.compact p) { margin:4px auto 12px; max-width:27em; line-height:1.8; }
.search-page :deep(.collection-empty.compact h2) { font:600 24px/1.5 var(--font-serif); }
.results-bar { display:flex; justify-content:space-between; align-items:baseline; gap:8px; }
.index-retry { font:var(--type-meta); min-height:32px; white-space:nowrap; }
.results-heading { display:flex; align-items:baseline; gap:8px; font:600 16px/1.5 var(--font-sans); margin:6px 0 0; }
.results-heading small { color:var(--muted); font:var(--type-meta); }
.search-bar {
  display: flex;
  gap: 10px;
}
.search-bar .el-input { flex:1; min-width:0; }
.search-bar :deep(.el-input__wrapper) {
  background:transparent; border-radius:0; padding-inline:5px;
  box-shadow:inset 0 -1px var(--line-strong);
}
.search-bar :deep(.el-input__wrapper.is-focus) { box-shadow:inset 0 -2px var(--accent); }
.search-bar :deep(.el-input__inner) { color:var(--ink); font-size:16px; }
.search-bar :deep(.el-input__inner::placeholder) { color:var(--muted); }
.scope-fields { display:grid; gap:18px; padding:4px; }
.scope-caption { color:var(--muted); font:var(--type-meta); margin:8px 0 0; }
.scope-trigger.active { color:var(--accent-deep); border-color:var(--accent); background:color-mix(in srgb,var(--accent) 9%,transparent); }
.scope-fields small { color:var(--muted); }
.filter-error { color: var(--danger); }
.scope-trigger:not(:disabled):hover { background:color-mix(in srgb,var(--accent) 10%,var(--surface)); }
.type-filter {
  --slot:clamp(50px,15vw,64px);
  position:relative; display:flex; overflow-x:auto; scrollbar-width:none; margin:8px 0 0;
}
.type-filter label { position:relative; flex:0 0 var(--slot); }
.type-filter input { position:absolute; inset:0; margin:0; width:100%; height:100%; opacity:0; cursor:pointer; }
.type-filter label > span {
  display:grid; place-items:center; height:44px; border-radius:10px; color:var(--ink-2);
  font-size:15px; transition:color .17s, background-color .17s;
}
@media (hover:hover) {
  .type-filter label:hover > span { color:var(--accent-deep); background:color-mix(in srgb,var(--accent) 5%,transparent); }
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
.result-container {
  margin-top:8px; padding:4px clamp(20px,3vw,46px) 10px;
  background:var(--paper-background); box-shadow:var(--paper-shadow),var(--shadow-card);
  border:1px solid var(--line); border-radius:12px var(--radius-card) var(--radius-card) 12px;
  scrollbar-width:thin; scrollbar-color:color-mix(in srgb,var(--muted) 40%,transparent) transparent;
}
.month-heading {
  display:flex; align-items:center; gap:18px; padding:16px 0 6px;
  color:var(--warm); font:600 17px/1.6 var(--font-serif);
}
.month-heading::after { content:''; flex:1; height:1px; background:var(--line); }
.result-container li + li:not(:has(.month-heading)) { border-top:1px solid var(--line); }
.hit-row { display:flex; align-items:center; position:relative; gap:8px; }
.result-hit {
  display:grid; grid-template-columns:54px minmax(0,1fr) auto; align-items:center; text-align:left;
  min-width:0; flex:1; padding:6px; gap:0 10px; border:0; min-height:64px;
}
.result-hit::after { content:''; position:absolute; inset:0; }
.day-number { grid-area:1 / 1 / 3; text-align:center; color:var(--muted); font:var(--type-meta); }
.day-number strong { display:block; font:500 15px/1.5 var(--font-numeral); color:var(--ink-2); }
.result-line { display:flex; align-items:center; gap:10px; grid-column:2; min-width:0; }
.result-line:not(:has(+ .result-snippet)) { grid-row:1/3; }
.note-kind { display:inline-flex; align-items:center; gap:4px; color:var(--ink-2); font:var(--type-meta); white-space:nowrap; }
.note-kind svg { width:16px; height:16px; }
.result-title, .result-snippet { white-space:nowrap; overflow:hidden; text-overflow:ellipsis; }
.result-title { font:600 18px/1.45 var(--font-serif); color:var(--ink); }
.result-snippet { grid-column:2; margin:0; font:14px/1.6 var(--font-sans); color:var(--ink-2); }
.result-hit mark { background:color-mix(in srgb,var(--warm) 14%,transparent); color:var(--warm); border-radius:2px; }
.hit-photo { grid-area:1 / 3 / 3; width:54px; height:36px; object-fit:cover; border-radius:6px; }
.indexed .result-hit { grid-template-columns:42px minmax(0,1fr) auto; min-height:0; height:100%; padding-block:0; }
.indexed .day-number { display:flex; align-items:baseline; gap:2px; }
.indexed .day-number strong { font-size:21px; }
.indexed .hit-row:has(.folio) .result-line::after { content:''; flex:1; border-bottom:1px dotted var(--line-strong); }
.folio { min-width:64px; text-align:right; color:var(--warm); white-space:nowrap; font:600 15px/1.5 var(--font-serif); }
.folio small { font:var(--type-meta); color:var(--muted); }
@media(max-width:650px) {
  .search-bar { gap:6px; }
  .search-bar :is(.quiet-button,.el-button) { padding-inline:10px; }
  .result-container { padding-inline:15px 8px; }
  .hit-row { gap:4px; }
  .result-container .result-hit { grid-template-columns:40px minmax(0,1fr) auto; gap:0 4px; padding-inline:0; }
  .result-container.indexed .result-hit { grid-template-columns:32px minmax(0,1fr) auto; }
  .day-number.compact strong { font-size:12px; }
  .indexed .day-number strong { font-size:17px; }
  .result-title { font-size:16px; }
  .result-line { gap:4px; }
  .result-line :is(.kind,.note-kind) { font-size:0; gap:0; }
  .hit-photo { width:36px; height:28px; }
  .folio { font-size:13px; min-width:46px; }
}
@media(max-width:420px) { .hit-row:has(.day-contents) .hit-photo { display:none; } }

.search-body,.search-controls,.search-body .search-results { display:contents; }
.search-controls > *, .search-body .search-results > :not(.scroll-content) { flex-shrink:0; }
.yearbook-frame :deep(.tool-heading) { margin-bottom:var(--book-gap); }
.yearbook-frame .index-pager { grid-row:3; }
.search-paper .search-results { display:flex; flex-direction:column; min-height:0; }
.search-paper .search-results:not(:has(.result-container)) { overflow:auto; }
.search-paper .results-bar { flex:none; padding-inline:4px; }
.search-paper .results-heading { margin:0; color:var(--muted); font:var(--type-meta); }
.search-paper .index-leaf { padding-inline:3px; }
.search-paper .month-heading { padding:0; height:var(--index-month); font-size:19px; }
.indexed .hit-row { height:var(--index-line); }
.indexed .hit-photo { max-height:calc(var(--index-line) - 4px); }
.result-container.indexed li + li:not(:has(.month-heading)) { border:0; box-shadow:inset 0 1px var(--line); }
.search-paper .scope-caption { margin:0 0 4px; overflow-wrap:anywhere; }
.search-paper .result-container:focus-visible { outline-offset:-2px; }
.search-paper .search-results:has(.collection-empty,.result-empty) { justify-content:safe center; }
@media(min-width:900px) {
  .search-paper .search-results:has(.collection-empty,.result-empty) { width:45%; }
  .search-paper .results-bar { min-height:28px; align-items:center; }
}
.search-paper .result-container {
  min-height:0; flex:1; padding:0; margin:0; overflow:clip; scrollbar-gutter:auto; border:none;
  border-radius:0; background:none; box-shadow:none;
}

.search-paper .hit-row :deep(.types) { display:none; }
#search-tools { flex:1; min-width:0; }
#search-tools .index-tools { display:flex; align-items:center; justify-content:center; gap:clamp(8px,2vw,32px); }
#search-tools form { flex:1; min-width:0; max-width:540px; }
#search-tools .type-filter { margin:0; --slot:clamp(42px,4vw,60px); }
#search-tools .search-bar > button { white-space:nowrap; }
@media(min-width:900px) { .yearbook-frame :deep(.heading-text) { flex:none; } }
@media(min-width:900px) and (max-width:1100px) {
  #search-tools .search-bar { gap:6px; }
  #search-tools .search-bar > button { padding-inline:10px; }
  .yearbook-frame :deep(.tool-heading) { gap:8px; }
  .yearbook-frame :deep(h1) { font-size:21px; }
}
@media(min-width:900px) and (max-width:1250px) {
  .search-paper .result-hit { padding-inline:0; gap:0 4px; }
  .search-paper .result-line { gap:5px; }
  .search-paper .result-line :is(.kind,.note-kind) { font-size:0; gap:0; }
  .search-paper .hit-photo { width:36px; height:28px; }
  .search-paper .folio { min-width:48px; }
}
@media(max-width:899px) {
  .search-paper .results-heading { font-size:16px; }
  .search-paper .type-filter { margin-top:2px; --slot:calc(100% / 6); }
  .search-paper .result-container { padding-inline:2px; }
}
</style>
