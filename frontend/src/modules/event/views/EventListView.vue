<script setup lang="ts">
import RecordActions from '@/shared/components/RecordActions.vue'
/**
 * 重要事件列表：分页 + 新建/编辑弹窗 + 删除确认（视觉略醒目）。
 */
import { useRoute, useRouter } from 'vue-router'
import { onMounted, ref } from 'vue'
import { ElButton, ElMessage, ElMessageBox } from 'element-plus'
import AppDialog from '@/shared/components/AppDialog.vue'
import AppEmpty from '@/shared/components/AppEmpty.vue'
import AppLoading from '@/shared/components/AppLoading.vue'
import AppPagination from '@/shared/components/AppPagination.vue'
import { usePreviewStore } from '@/stores/preview'
import { useTimelineStore } from '@/modules/timeline/stores/timeline'
import { todayKey, validDateKey } from '@/shared/utils/date'
import EventForm from '../components/EventForm.vue'
import { eventApi, type EventFormValue, type EventPayload } from '../api/event.api'
import type { ImportantEvent } from '@/shared/types/entities'

const route=useRoute(), router=useRouter()
const preview = usePreviewStore()
const timeline = useTimelineStore()

const loading = ref(false)
const error = ref(false)
const list = ref<ImportantEvent[]>([])
const total = ref(0)
const page = ref(1)
const pageSize = ref(10)

const dialogOpen = ref(false)
const dialogMode = ref<'create' | 'edit'>('create')
const dialogInitial = ref<EventFormValue | null>(null)
const submitting = ref(false)

async function loadEventPage() {
  loading.value = true
  error.value = false
  try {
    const res = await eventApi.list({ page: page.value, pageSize: pageSize.value })
    list.value = res.records
    total.value = res.total
  } catch {
    error.value = true
  } finally {
    loading.value = false
  }
}

function onPageChange(payload: { page: number; pageSize: number }) {
  page.value = payload.page
  pageSize.value = payload.pageSize
  loadEventPage()
}

function openCreate(date: string = todayKey()) {
  dialogMode.value = 'create'
  dialogInitial.value = {
    title: '',
    eventDate: date,
    description: '',
    stageId: '',
    diaryId: '',
    mediaIds: [],
  }
  dialogOpen.value = true
}

function openEdit(e: ImportantEvent) {
  dialogMode.value = 'edit'
  dialogInitial.value = {
    id: e.id,
    title: e.title,
    eventDate: e.eventDate,
    description: e.description ?? '',
    stageId: e.stageId ?? '',
    diaryId: e.diaryId ?? '',
    mediaIds: [...e.mediaIds],
  }
  dialogOpen.value = true
}

function closeDialog() {
  if (submitting.value) return
  preview.discard()
  dialogOpen.value = false
  dialogInitial.value = null
  const back = route.query.back
  if (typeof back === 'string' && back.startsWith('/timeline/day/')) void router.push(back)
}

async function saveEventFromForm(payload: EventPayload) {
  if (submitting.value) return
  submitting.value = true
  preview.markSaving()
  try {
    if (dialogMode.value === 'edit') {
      await eventApi.update(dialogInitial.value!.id!, payload)
    } else {
      await eventApi.create(payload)
    }
    preview.commit()
    await timeline.invalidateTimelineData()
    ElMessage.success(dialogMode.value === 'edit' ? '已保存' : '已创建')
    dialogOpen.value = false
    dialogInitial.value = null
    const back = route.query.back
    if (typeof back === 'string' && /^\/(manage\/library|timeline\/day\/)[^\\\\]*$/.test(back)) {
      await router.push(back)
    } else void loadEventPage()
  } catch {
    if (preview.draft) preview.setDraft({ ...preview.draft })
  } finally {
    submitting.value = false
  }
}

async function removeEvent(e: ImportantEvent) {
  try {
    await ElMessageBox.confirm(`确定删除事件「${e.title}」吗？`, '删除事件', { type: 'warning' })
  } catch {
    return
  }
  try {
    await eventApi.remove(e.id)
    timeline.invalidateTimelineData()
    ElMessage.success('已删除')
    if (list.value.length === 1 && page.value > 1) page.value -= 1
    loadEventPage()
  } catch {
    /* 错误提示由 http 拦截器统一处理 */
  }
}

onMounted(async () => {
  void loadEventPage()
  const createDate = route.query.createDate
  if (typeof createDate === 'string' && validDateKey(createDate)) {
    openCreate(createDate)
    return
  }
  const id = route.query.edit
  if (typeof id === 'string') {
    try { openEdit(await eventApi.get(id)) } catch { error.value = true }
  }
})
</script>

<template>
  <div class="list-page scroll-page">
    <header class="page-head">
      <div>
        <h1 class="page-title">重要事件</h1>
        <p class="page-sub">共 {{ total }} 个事件</p>
      </div>
      <ElButton type="primary" @click="openCreate()">新建事件</ElButton>
    </header>

    <AppLoading v-if="loading" text="正在加载事件…" />
    <div v-else-if="error" class="state-error" role="status">
      <p>加载失败，请稍后重试</p>
      <ElButton @click="loadEventPage">重试</ElButton>
    </div>
    <AppEmpty v-else-if="!list.length" text="还没有重要事件，标记一个值得纪念的时刻" />
    <div v-else class="event-list scroll-content" tabindex="0" aria-label="重要事件列表">
      <article v-for="e in list" :key="e.id" class="event-card">
        <div class="card-main">
          <h2 class="card-title">{{ e.title }}</h2>
          <p class="card-date">{{ e.eventDate }}{{ e.eventDate > todayKey() ? " · 计划" : "" }}</p>
          <p v-if="e.description" class="card-desc">{{ e.description }}</p>

        </div>
        <RecordActions @edit="openEdit(e)" @remove="removeEvent(e)" />
      </article>
    </div>

    <AppPagination :page="page" :page-size="pageSize" :total="total" @change="onPageChange" />

    <AppDialog :visible="dialogOpen" :title="dialogMode === 'edit' ? '编辑重要事件' : '新建重要事件'" width="620px" @close="closeDialog">
      <EventForm
        v-if="dialogInitial"
        :mode="dialogMode"
        :initial="dialogInitial"
        :submitting="submitting"
        @submit="saveEventFromForm"
        @cancel="closeDialog"
      />
    </AppDialog>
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
.state-error {
  padding: 48px 16px;
  text-align: center;
  color: var(--muted);
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 12px;
}
.event-list {
  display: flex;
  flex-direction: column;
  gap: 12px;
  margin-top: 18px;
}
.event-card {
  display: flex;
  justify-content: space-between;
  gap: 16px;
  background: var(--surface);
  border: 1px solid var(--line);
  border-left: 4px solid var(--mark-event);
  border-radius: var(--radius);
  box-shadow: var(--shadow-card);
  padding: 16px 18px;
}
.card-title {
  font: var(--type-subtitle);
}
.card-date {
  margin-top: 6px;
  font-size: 12.5px;
  color: var(--mark-event);
  font-weight: 600;
}
.card-desc {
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
summary {cursor:pointer;text-align:center;min-width:36px;color:var(--muted)}.card-main{min-width:0;overflow-wrap:anywhere}
</style>
