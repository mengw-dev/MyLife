<script setup lang="ts">
import RecordActions from '@/shared/components/RecordActions.vue'
/**
 * 日记列表：分页 + 关键词/日期区间/阶段筛选 + 新建/编辑/删除。
 */
import { onMounted, reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElButton, ElDatePicker, ElInput, ElMessage, ElMessageBox, ElOption, ElSelect } from 'element-plus'
import AppEmpty from '@/shared/components/AppEmpty.vue'
import AppLoading from '@/shared/components/AppLoading.vue'
import AppPagination from '@/shared/components/AppPagination.vue'
import { PATHS } from '@/shared/constants/paths'
import { diaryApi } from '../api/diary.api'
import { lifeStageApi } from '@/modules/life-stage/api/life-stage.api'
import { useTimelineStore } from '@/modules/timeline/stores/timeline'
import type { Diary, LifeStage } from '@/shared/types/entities'

const router = useRouter()
const timeline = useTimelineStore()

const loading = ref(false)
const error = ref(false)
const list = ref<Diary[]>([])
const filtered = ref(false)
let request = 0
const total = ref(0)
const page = ref(1)
const pageSize = ref(10)
const stageOptions = ref<LifeStage[]>([])

const filters = reactive({
  keyword: '',
  range: null as string[] | null,
  stageId: '',
})

async function loadDiaryPage() {
  const current = ++request
  loading.value = true
  error.value = false
  try {
    const res = await diaryApi.list({
      page: page.value,
      pageSize: pageSize.value,
      keyword: filters.keyword || undefined,
      from: filters.range?.[0],
      to: filters.range?.[1],
      stageId: filters.stageId || undefined,
    })
    if (current !== request) return
    filtered.value = !!(filters.keyword || filters.range || filters.stageId)
    list.value = res.records
    total.value = res.total
  } catch {
    if (current === request) error.value = true
  } finally {
    if (current === request) loading.value = false
  }
}

function applyDiaryFilters() {
  page.value = 1
  loadDiaryPage()
}

function resetDiaryFilters() {
  filters.keyword = ''
  filters.range = null
  filters.stageId = ''
  page.value = 1
  loadDiaryPage()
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
    await ElMessageBox.confirm(`确定删除「${d.title}」吗？`, '删除日记', { type: 'warning' })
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
  stageOptions.value = await lifeStageApi.list().catch(() => [] as LifeStage[])
  loadDiaryPage()
})
</script>

<template>
  <div class="list-page scroll-page">
    <header class="page-head">
      <div>
        <h1 class="page-title">日记高级筛选</h1>
        <p class="page-sub">共 {{ total }} 篇日记</p>
      </div>
      <ElButton type="primary" @click="newDiary">新建日记</ElButton>
    </header>

    <div class="filter-bar">
      <ElInput v-model="filters.keyword" placeholder="搜索标题 / 正文" clearable style="width: 180px" @keyup.enter="applyDiaryFilters" @clear="applyDiaryFilters" />
      <ElDatePicker
        v-model="filters.range"
        type="daterange"
        range-separator="至"
        start-placeholder="开始日期"
        end-placeholder="结束日期"
        value-format="YYYY-MM-DD"
      />
      <ElSelect v-model="filters.stageId" placeholder="阶段" clearable style="width: 150px">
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
    <div v-else-if="!list.length && filtered" class="state-error"><p>没有符合条件的记录</p><ElButton @click="resetDiaryFilters">清除筛选</ElButton></div>
    <AppEmpty v-else-if="!list.length" text="还没有日记，写一篇记录当下吧" />
    <div v-else class="diary-list scroll-content" tabindex="0" aria-label="日记列表">
      <article v-for="d in list" :key="d.id" class="diary-card">
        <div class="card-main">
          <h2 class="card-title">{{ d.title }}</h2>
          <p class="card-meta">
            <span class="date">{{ d.recordDate }}</span>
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
.page-head {
  display: flex;
  justify-content: space-between;
  align-items: flex-end;
  gap: 12px;
  flex-wrap: wrap;
}
.page-title {
  font: 600 clamp(24px, 3vw, 32px)/1.4 var(--font-sans);
}
.page-sub {
  margin-top: 4px;
  color: var(--muted);
  font-size: 12.5px;
}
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
</style>
