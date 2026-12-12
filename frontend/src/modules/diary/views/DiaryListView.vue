<script setup lang="ts">
import { mediaThumbnailUrl, trialIllustrationUrl } from '@/shared/utils/media'
import WeatherLabel from '@/shared/components/WeatherLabel.vue'
import { deletionMessage } from '@/modules/trash/deletionMessage'
import CatalogToolHeader from '@/modules/library/CatalogToolHeader.vue'
import RecordActions from '@/shared/components/RecordActions.vue'
/**
 * 日记列表：分页 + 关键词/日期区间/阶段筛选 + 新建/编辑/删除。
 */
import { computed, onMounted, reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElButton, ElDatePicker, ElInput, ElMessage, ElMessageBox, ElOption, ElSelect } from 'element-plus'
import DateRangeFields from '@/shared/components/DateRangeFields.vue'
import { validDateKey } from '@/shared/utils/date'
import AppEmpty from '@/shared/components/AppEmpty.vue'
import AppLoading from '@/shared/components/AppLoading.vue'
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
const page = ref(1)
const pageSize = ref(10)
const stageOptions = ref<LifeStage[]>([])

const filters = reactive({
  keyword: '',
  from: '',
  to: '',
  stageId: '',
})

const range = computed({
  get: () => filters.from && filters.to ? [filters.from, filters.to] : null,
  set: (value: string[] | null) => {
    filters.from = value?.[0] ?? ''
    filters.to = value?.[1] ?? ''
  },
})

function readFilters() {
  return {
    keyword: filters.keyword.trim() || undefined,
    from: filters.from || undefined,
    to: filters.to || undefined,
    stageId: filters.stageId || undefined,
  }
}
const applied = ref(readFilters())

function loadDiaryPage() {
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
  range.value = null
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
  router.push(PATHS.diaryEdit(d.id))
}

async function removeDiary(d: Diary) {
  try {
    await ElMessageBox.confirm(deletionMessage(d.title), '删除日记', { type: 'warning' })
  } catch {
    return
  }
  try {
    await diaryApi.remove(d.id)
    timeline.invalidateTimelineData()
    ElMessage.success('已删除')
    if (list.value.length === 1 && page.value > 1) page.value -= 1
    loadDiaryPage()
  } catch {
    /* 错误提示由 http 拦截器统一处理 */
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
  <div class="list-page scroll-page">
    <CatalogToolHeader title="日记高级筛选" :count="total + ' 篇日记'">
      <ElButton type="primary" @click="newDiary">新建日记</ElButton>
    </CatalogToolHeader>

    <div class="filter-bar">
      <ElInput v-model="filters.keyword" aria-label="日记关键词" placeholder="搜索日记标题或正文" clearable class="keyword-filter" @keyup.enter="applyDiaryFilters" @clear="applyDiaryFilters" />
      <ElDatePicker
        v-model="range"
        type="daterange"
        range-separator="至"
        start-placeholder="开始日期"
        end-placeholder="结束日期"
        value-format="YYYY-MM-DD"
      />
      <DateRangeFields class="mobile-dates" v-model:from="filters.from" v-model:to="filters.to" />
      <ElSelect v-model="filters.stageId" aria-label="按人生阶段筛选" placeholder="全部阶段" clearable class="stage-filter">
        <ElOption v-for="s in stageOptions" :key="s.id" :label="s.name" :value="s.id" />
      </ElSelect>
      <ElButton @click="applyDiaryFilters">搜索</ElButton>
      <ElButton @click="resetDiaryFilters">重置</ElButton>
    </div>

    <AppLoading v-if="loading" text="正在加载日记…" />
    <div v-else-if="error" class="state-error" role="status">
      <p>加载失败，请稍后重试</p>
      <ElButton @click="loadDiaryPage">重试</ElButton>
    </div>
    <div v-else-if="!list.length && (applied.keyword || applied.from || applied.to || applied.stageId)" class="state-error"><p>没有符合条件的记录</p><ElButton @click="resetDiaryFilters">清除筛选</ElButton></div>
    <AppEmpty v-else-if="!list.length" text="还没有日记，写一篇记录当下吧" />
    <div v-else class="diary-list scroll-content" tabindex="0" aria-label="日记列表">
      <article v-for="d in list" :key="d.id" class="diary-card">
        <img v-if="d.mediaIds?.length || d.illustrationId" class="cover-thumb" loading="lazy"
          :src="d.mediaIds?.length ? mediaThumbnailUrl(d.mediaIds[0]) : trialIllustrationUrl(d.illustrationId,'small') || undefined" alt="">
        <div class="card-main">
          <h2 class="card-title">
            <RouterLink :to="PATHS.timelineDay(d.recordDate) + '/diary/' + d.id">{{ d.title }}</RouterLink>
          </h2>
          <p class="card-meta">
            <span class="date">{{ d.recordDate }}</span><WeatherLabel v-if="d.weatherCode" :code="d.weatherCode" />
            <span v-if="d.stageId" class="stage">{{ resolveStageName(d.stageId) }}</span>
          </p>
          <p class="card-excerpt">{{ d.content }}</p>

        </div>
        <RecordActions @edit="editDiary(d)" @remove="removeDiary(d)" />
      </article>
    </div>

    <AppPagination :page="page" :page-size="pageSize" :total="total" @change="onPageChange" />
  </div>
</template>

<style scoped>
.filter-bar {
  display: flex;
  gap: 8px;
  flex-wrap: wrap;
  align-items: center;
  margin: 18px 0;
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
.card-actions {
  display: flex;
  flex-direction: column;
  gap: 4px;
  justify-content: center;
}
summary{cursor:pointer;text-align:center}.filter-bar>*{max-width:100%}.card-main{min-width:0;overflow-wrap:anywhere}
.keyword-filter { width:180px; }
.stage-filter { width:150px; }
@media (max-width:560px) {
  .filter-bar { display:grid; grid-template-columns:minmax(0,1fr) auto auto; }
  .filter-bar > .el-input, .filter-bar :deep(.el-date-editor--daterange) { grid-column:1 / -1; width:100%; min-width:0; box-sizing:border-box; }
  .filter-bar > .el-select { width:100%; min-width:0; }
  .filter-bar > .el-button { margin:0; }
}
.mobile-dates { display:none; }
.card-title a { color:inherit; }
.card-title a:hover { color:var(--accent-deep); }
.card-meta { flex-wrap:wrap; align-items:center; }
@media(max-width:720px) {
  .filter-bar :deep(.el-date-editor--daterange) { display:none; }
  .filter-bar .mobile-dates { display:grid; width:100%; grid-column:1 / -1; }
  .filter-bar .keyword-filter { width:100%; }
}
</style>
