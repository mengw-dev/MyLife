<script setup lang="ts">
import { ApiError } from '@/shared/api/http'
import { mediaThumbnailUrl, trialIllustrationUrl } from '@/shared/utils/media'
import WeatherLabel from '@/shared/components/WeatherLabel.vue'
import { confirmRecordDeletion } from '@/shared/composables/confirmRecordDeletion'
import CatalogToolHeader from '@/shared/components/CatalogToolHeader.vue'
import RecordActions from '@/shared/components/RecordActions.vue'
/**
 * 日记列表：分页 + 关键词/日期区间/阶段筛选 + 新建/编辑/删除。
 */
import { computed, onMounted, reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElButton, ElInput, ElMessage, ElOption, ElSelect } from 'element-plus'
import SearchDateRange from '@/modules/search/components/SearchDateRange.vue'
import LifeStageSelect from '@/modules/life-stage/components/LifeStageSelect.vue'
import AppDialog from '@/shared/components/AppDialog.vue'
import DiaryDateRange from '../components/DiaryDateRange.vue'
import { validDateKey } from '@/shared/utils/date'
import CollectionEmpty from '@/shared/components/CollectionEmpty.vue'
import AppLoading from '@/shared/components/AppLoading.vue'
import { useListVisit } from '@/shared/composables/useListVisit'
import { useLatestPage } from '@/shared/composables/useLatestPage'
import AppPagination from '@/shared/components/AppPagination.vue'
import { PATHS } from '@/shared/constants/paths'
import { diaryApi } from '../api/diary.api'
import { lifeStageApi } from '@/modules/life-stage/api/life-stage.api'
import { useTimelineStore } from '@/modules/timeline/stores/timeline'
import type { Diary, LifeStage } from '@/shared/types/entities'

const router = useRouter()
const timeline = useTimelineStore()

const { loading, failed: error, records: list, total, loadPage } = useLatestPage<Diary>()
const visit = useListVisit(loading)
const page = ref(visit.initialPage)
const pageSize = ref(visit.initialSize)
const stageOptions = ref<LifeStage[]>([])

function queryValue(key: string) {
  const raw = visit.route.query[key]
  return typeof raw === 'string' ? raw : ''
}
const filters = reactive({
  keyword: queryValue('keyword'),
  from: validDateKey(queryValue('from')) ? queryValue('from') : '',
  to: validDateKey(queryValue('to')) ? queryValue('to') : '',
  stageId: /^\d+$/.test(queryValue('stageId')) ? queryValue('stageId') : '',
})
const mobileOpen = ref(false)
const draft = reactive({ from:'', to:'', stageId:'' })
const dates = ref<InstanceType<typeof SearchDateRange>>()
const stagePicker = ref<InstanceType<typeof LifeStageSelect>>()
const scope = computed(() => [
  (filters.from || filters.to) && dateLabel.value,
  filters.stageId && resolveStageName(filters.stageId),
].filter(Boolean).join(' · '))

function showScope() {
  Object.assign(draft, { from:filters.from, to:filters.to, stageId:filters.stageId })
  mobileOpen.value = true
}

function applyScope(clear = false) {
  if (!clear && ((draft.from && !validDateKey(draft.from)) || (draft.to && !validDateKey(draft.to))
    || (draft.from && draft.to && draft.from > draft.to))) {
    ElMessage.warning('请检查日期范围。')
    return
  }
  Object.assign(filters, clear ? { from:'', to:'', stageId:'' } : draft)
  mobileOpen.value = false
  applyDiaryFilters()
}

const pickingDates = ref(false)
const dateLabel = computed(() => {
  if (filters.from && filters.to) return filters.from === filters.to ? filters.from : filters.from + ' 至 ' + filters.to
  if (filters.from) return filters.from + ' 起'
  if (filters.to) return '截至 ' + filters.to
  return '全部日期'
})

function applyDates(from: string, to: string) {
  filters.from = from
  filters.to = to
  pickingDates.value = false
  applyDiaryFilters()
}

function readFilters() {
  return {
    keyword: filters.keyword.trim() || undefined,
    from: filters.from || undefined,
    to: filters.to || undefined,
    stageId: filters.stageId || undefined,
  }
}
const applied = ref(readFilters())
const firstDiary = computed(() => !loading.value && !error.value && total.value === 0
  && !Object.values(applied.value).some(Boolean))

function loadDiaryPage() {
  visit.sync(page.value, pageSize.value, applied.value)
  return loadPage(() => diaryApi.list({ ...applied.value, page: page.value, pageSize: pageSize.value }))
}

function applyDiaryFilters() {
  if ((filters.from && !validDateKey(filters.from)) || (filters.to && !validDateKey(filters.to))
    || (filters.from && filters.to && filters.from > filters.to)) {
    ElMessage.warning('请检查日期，开始日期须早于或等于结束日期。')
    return
  }
  applied.value = readFilters()
  page.value = 1
  loadDiaryPage()
}

function resetDiaryFilters() {
  filters.keyword = ''
  filters.from = ''
  filters.to = ''
  filters.stageId = ''
  applyDiaryFilters()
}

function onPageChange(payload: { page: number; pageSize: number }) {
  page.value = payload.page
  pageSize.value = payload.pageSize
  loadDiaryPage()
}

function newDiary() {
  router.push(PATHS.diaryNew)
}

function editDiary(d: Diary) {
  visit.remember(d.id)
  router.push({ path: PATHS.diaryEdit(d.id), query: { fromList: visit.route.fullPath } })
}

async function removeDiary(d: Diary) {
  try {
    await confirmRecordDeletion(d.title, '删除日记')
  } catch {
    return
  }
  try {
    await diaryApi.remove(d.id, d.version)
    timeline.invalidateTimelineData()
    ElMessage.success('已删除')
    if (list.value.length === 1 && page.value > 1) page.value -= 1
    loadDiaryPage()
  } catch (cause) {
    if (cause instanceof ApiError && cause.code === 40902) void loadDiaryPage()
  }
}

function resolveStageName(id: string | null): string {
  if (!id) return ''
  return stageOptions.value.find((s) => s.id === id)?.name ?? '未分类'
}

onMounted(async () => {
  loadDiaryPage()
  stageOptions.value = await lifeStageApi.list().catch(() => [] as LifeStage[])
})
</script>

<template>
  <div class="list-page scroll-page" :class="{ introductory: firstDiary }">
    <CatalogToolHeader title="查找日记" :count="firstDiary || error ? undefined : total + ' 篇日记'">
      <button v-if="!firstDiary" type="button" class="primary-link" @click="newDiary">＋ 写日记</button>
    </CatalogToolHeader>

    <div v-if="!firstDiary" class="filter-bar">
      <ElInput v-model="filters.keyword" aria-label="日记关键词" placeholder="搜索日记标题或正文" clearable class="keyword-filter" @keyup.enter="applyDiaryFilters" @clear="applyDiaryFilters" />
      <button class="date-trigger" type="button" aria-haspopup="dialog" @click="pickingDates = true">
        <svg aria-hidden="true" viewBox="0 0 24 24" width="18" height="18" fill="none" stroke="currentColor" stroke-width="1.6" stroke-linecap="round">
          <rect x="3" y="5" width="18" height="16" rx="3" /><path d="M7 3v4m10-4v4M3 10h18M8 15h3" />
        </svg>
        <span>{{ dateLabel }}</span>
      </button>
      <ElSelect v-model="filters.stageId" aria-label="按人生阶段筛选" placeholder="全部阶段" clearable class="stage-filter">
        <ElOption v-for="s in stageOptions" :key="s.id" :label="s.name" :value="s.id" />
      </ElSelect>
      <button type="button" class="quiet-button" @click="applyDiaryFilters">搜索</button>
      <button type="button" class="reset" @click="resetDiaryFilters">重置</button>
    </div>
    <div v-if="!firstDiary" class="phone-scope">
      <button type="button" class="quiet-button" aria-haspopup="dialog" @click="showScope">{{ scope || '日期与阶段' }} ⌄</button>
      <button v-if="scope" class="reset" type="button" @click="applyScope(true)">清空筛选</button>
    </div>
    <AppDialog v-if="mobileOpen" visible title="日期与阶段" width="480px" @close="mobileOpen = false">
      <div class="scope-content">
        <SearchDateRange ref="dates" v-model:from="draft.from" v-model:to="draft.to" @collapsed="stagePicker?.reposition()" />
        <LifeStageSelect ref="stagePicker" v-model="draft.stageId" themed empty-label="全部阶段" @open="dates?.close()" />
      </div>
      <template #footer>
        <button type="button" class="quiet-button" @click="applyScope(true)">重置</button>
        <button type="button" class="primary-link" @click="applyScope()">应用筛选</button>
      </template>
    </AppDialog>
    <DiaryDateRange v-if="pickingDates" :from="filters.from" :to="filters.to" @apply="applyDates" @close="pickingDates = false" />

    <AppLoading v-if="loading" text="正在加载日记…" />
    <div v-else-if="error" class="state-error" role="status">
      <p>加载失败，请稍后重试</p>
      <ElButton @click="loadDiaryPage">重试</ElButton>
    </div>
    <CollectionEmpty v-else-if="firstDiary" title="写下第一篇日记" description="今天有什么小事，想留给以后的自己？"
      action="写日记" @action="newDiary" />
    <CollectionEmpty v-else-if="!list.length" filtered title="没有符合条件的日记"
      description="换个关键词，或扩大日期范围再找找。" action="清除筛选" @action="resetDiaryFilters" />
    <div v-else data-reading-list class="diary-list scroll-content" tabindex="0" aria-label="日记列表">
      <article v-for="d in list" :key="d.id" class="diary-card">
        <img v-if="d.mediaIds?.length || d.illustrationId" class="cover-thumb" loading="lazy"
          :src="d.mediaIds?.length ? mediaThumbnailUrl(d.mediaIds[0]) : trialIllustrationUrl(d.illustrationId,'small') || undefined" alt="">
        <RouterLink class="card-main" :data-reading-id="d.id" @click="visit.remember(d.id)"
            :to="{ path: PATHS.timelineDay(d.recordDate) + '/diary/' + d.id, query: { fromList: visit.route.fullPath } }">
          <h2 class="card-title">
            {{ d.title }}
          </h2>
          <p class="card-meta">
            <span class="date">{{ d.recordDate }}</span><WeatherLabel v-if="d.weatherCode" :code="d.weatherCode" />
            <span v-if="d.stageId" class="stage">{{ resolveStageName(d.stageId) }}</span>
          </p>
          <p class="card-excerpt">{{ d.content }}</p>

        </RouterLink>
        <RecordActions @edit="editDiary(d)" @remove="removeDiary(d)" />
      </article>
    </div>

    <AppPagination v-if="!error" class="diary-pages" :page="page" :page-size="pageSize" :total="total" @change="onPageChange" />
  </div>
</template>

<style scoped>
.introductory { min-height: min(70dvh, 720px); }
.filter-bar {
  display: grid;
  grid-template-columns: minmax(180px, 1fr) minmax(220px, auto) minmax(130px, 174px) auto auto;
  gap: 10px;
  align-items: center;
  margin: 0 0 18px;
}
.state-error {
  padding: 48px 16px;
  text-align: center;
  color: var(--muted);
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 12px;
}
.diary-list {
  display: flex;
  flex-direction: column;
  gap: 12px;
}
.diary-card {
  display: flex;
  justify-content: space-between;
  gap: 16px;
  background: var(--surface);
  border: 1px solid var(--line);
  border-radius: var(--radius);
  box-shadow: var(--shadow-panel);
  padding: 16px 18px;
}
.card-title {
  font-size: 15px;
}
.card-meta {
  margin-top: 6px;
  display: flex;
  gap: 12px;
  font-size: 12.5px;
  color: var(--muted);
}
.card-meta .date {
  font-family: var(--font-serif);
  color: var(--ink-2);
}
.card-meta .stage {
  color: var(--accent-deep);
}
.card-excerpt {
  margin-top: 8px;
  color: var(--ink-2);
  font-size: 13.5px;
  white-space: pre-wrap;
}
.card-main { min-width:0; overflow-wrap:anywhere; }
.filter-bar > * { min-width: 0; }
.filter-bar :deep(.el-input__wrapper), .filter-bar :deep(.el-select__wrapper), .date-trigger {
  min-height: 44px; border-radius: 13px; background: var(--surface); padding-inline: 14px;
}
.date-trigger {
  display: flex; gap: 9px; align-items: center; color: var(--ink-2); font-size: 14px;
  border: 1px solid var(--line); font-variant-numeric: tabular-nums;
}
.date-trigger svg { color: var(--accent); flex: none; }
.date-trigger:hover { border-color: var(--accent); }
.filter-bar .quiet-button { min-height: 44px; padding-inline: 22px; }
.reset { border: none; background: none; color: var(--accent-deep); min-height: 44px; font: var(--type-meta); }
.reset:hover { text-decoration: underline; }
.diary-pages :deep(.el-pagination) { --el-pagination-button-bg-color: transparent; --el-pagination-button-disabled-bg-color: transparent; }
.diary-pages :deep(.el-pagination.is-background :is(button, .el-pager li)) { border-radius: 50%; }
.diary-pages :deep(.el-pagination__total) { display: none; }
.diary-pages :deep(.el-select__wrapper) { background: transparent; box-shadow: none; }
.card-title a { color:inherit; }
.card-main:hover .card-title { color:var(--accent-deep); }
.card-meta { flex-wrap:wrap; align-items:center; }
@media(max-width:850px) {
  .filter-bar { grid-template-columns:minmax(0,1fr) auto auto; gap:8px; }
  .keyword-filter, .date-trigger { grid-column: 1/-1; }
  .filter-bar .quiet-button { padding-inline: 14px; }
}
.phone-scope { display:none; }
.scope-content { display:grid; gap:18px; padding:4px; }
@media(max-width:760px) {
  .filter-bar { grid-template-columns:minmax(0,1fr) auto; }
  .filter-bar :is(.stage-filter,.date-trigger,.reset) { display:none; }
  .keyword-filter { grid-column:auto; }
  .phone-scope { display:flex; flex-wrap:wrap; gap:8px; margin-bottom:12px; }
  .phone-scope button { min-height:44px; white-space:normal; overflow-wrap:anywhere; }
}
</style>
