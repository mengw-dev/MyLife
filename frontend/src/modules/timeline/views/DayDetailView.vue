<script setup lang="ts">
import { computed, defineAsyncComponent, nextTick, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import ResourceState from '@/shared/components/ResourceState.vue'
import CollectionEmpty from '@/shared/components/CollectionEmpty.vue'
import { parseDateKey, toDateKey, todayKey } from '@/shared/utils/date'
import AppPopover from '@/shared/components/AppPopover.vue'
import RecordKind from '@/shared/components/RecordKind.vue'
import { useAuthStore } from '@/stores/auth'
import { cloudDiaryAvailable } from '@/modules/diary/api/diaryDraft.api'
import { draftKey } from '@/modules/diary/draft'
import ReadingNavigation from '../components/ReadingNavigation.vue'
import TimelineFilter from '../components/TimelineFilter.vue'
import { useListVisit } from '@/shared/composables/useListVisit'
import EntrySummary from '../components/EntrySummary.vue'
import TimelinePager from '../components/TimelinePager.vue'
import { useTimeline } from '../composables/useTimeline'
import { useTimelineStore } from '../stores/timeline'
import { ENTRY_LABELS, ENTRY_TYPES, type EntryType } from '../types/timeline'

const route = useRoute()
const router = useRouter()
const auth = useAuthStore()
const timeline = useTimeline()
const store = useTimelineStore()
const DayRecordDialog = defineAsyncComponent(() => import('../components/DayRecordDialog.vue'))
const composing = ref<EntryType>()
const editingId = ref<string>()
const groupsElement = ref<HTMLElement>()
const saved = ref<{ id: string; date: string; type: EntryType }>()
let restoreScroll: number | undefined
const date = computed(() => String(route.params.date))
const dayHeading = computed(() => {
  const day = parseDateKey(date.value)
  return { number: String(day.getDate()).padStart(2, '0'), month: day.getMonth() + 1, monthDay: `${day.getMonth() + 1}月${day.getDate()}日`, year: day.getFullYear(),
    weekday: day.toLocaleDateString('zh-CN', { weekday: 'long' }) }
})
const { data, error, loading, retry } = timeline.load(() => timeline.day(date.value))
const groupKey = { diary: 'diaries', study: 'studyRecords', event: 'events' } as const
const readingOrder: EntryType[] = ['event', 'diary', 'study']
const visit = useListVisit(loading)
const groups = computed(() => readingOrder.filter(type => !timeline.types.value || timeline.types.value.split(',').includes(type)))
const isEmpty = computed(() => !!data.value && groups.value.every(type => data.value!.pagination[type].total === 0))

function refreshRecords() {
  restoreScroll = groupsElement.value?.scrollTop
  store.invalidateTimelineData()
}
watch(loading, async busy => {
  if (busy || restoreScroll === undefined) return
  await nextTick()
  groupsElement.value?.scrollTo({ top: restoreScroll })
  restoreScroll = undefined
})

function onSaved(entry: NonNullable<typeof saved.value>) {
  saved.value = entry
  closeEditor()
  refreshRecords()
}

function openEditor(type: EntryType, id?: string) {
  if (type === 'diary' && cloudDiaryAvailable && auth.user && !auth.user.trial) {
    // 旧日视图草稿及保存回执继续走原弹窗，避免丢失本标签页已存在的输入。
    const localKey = draftKey(auth.user.id, id ? 'edit.' + id : 'new.' + date.value)
    let hasLegacyDraft = false
    if (!id) {
      try {
        hasLegacyDraft = !!(sessionStorage.getItem(localKey) || sessionStorage.getItem(localKey + ':pending-create'))
      } catch { /* Browser storage is optional. */ }
    }
    if (!hasLegacyDraft) {
      void router.push(id
        ? { name: 'manage-diary-edit', params: { id }, query: { back: route.fullPath } }
        : { name: 'manage-diary-new', query: { back: route.fullPath, recordDate: date.value, stageId: timeline.stageId.value } })
      return
    }
  }
  editingId.value = id
  composing.value = type
}

function closeEditor() {
  composing.value = undefined
  editingId.value = undefined
}

function navigateByDays(delta: number) {
  const day = parseDateKey(date.value)
  day.setDate(day.getDate() + delta)
  if (day.getFullYear() >= 1000 && day.getFullYear() <= 9999) {
    void router.push(timeline.dayLink(toDateKey(day)))
  }
}

function changeRecordPage(type: EntryType, page: number) {
  timeline.paginate(type + 'Page', page)
}
</script>

<template>
  <div class="app-page day-page">
    <ReadingNavigation :date="date">
      <button type="button" :disabled="date === '1000-01-01'" @click="navigateByDays(-1)">‹ 前一天</button>
      <button type="button" :disabled="date === '9999-12-31'" @click="navigateByDays(1)">后一天 ›</button>
    </ReadingNavigation>
    <div class="day-spread"><header class="day-heading">
      <p>{{ dayHeading.year }} 年 {{ dayHeading.month }} 月　·　{{ dayHeading.weekday }}<span v-if="date > todayKey()"> · 未来日期</span></p>
      <h1><time :datetime="date" :aria-label="dayHeading.monthDay">
        {{ dayHeading.number }}
      </time></h1>
      <AppPopover title="添加记录" :width="220">
        <template #trigger>＋ 添加记录</template>
        <template #default="{ close }">
          <div class="create-kinds">
            <button v-for="type in ENTRY_TYPES" :key="type" type="button" @click="close(); openEditor(type)"><RecordKind :type="type" /></button>
          </div>
        </template>
      </AppPopover>
      <p v-if="saved" class="saved-record" role="status">已保存{{ ENTRY_LABELS[saved.type] }}。
        <RouterLink :to="timeline.href('/day/' + saved.date + '/' + saved.type + '/' + saved.id, route.query)">查看刚保存的记录</RouterLink>
      </p>
    </header>
    <div class="day-content"><TimelineFilter v-if="timeline.types.value || (data && groups.filter(t => data!.pagination[t].total > 0).length > 1)" :types="timeline.types.value" @change="timeline.filter" />
    <ResourceState :loading="loading" :error="error" label="正在打开这一天…" @retry="retry">
      <template v-if="data">
        <section v-if="isEmpty" class="empty-day">
          <CollectionEmpty v-if="timeline.types.value || timeline.stageId.value" compact filtered title="当前筛选下没有记录" />
          <CollectionEmpty v-else compact illustration="house" title="这一天还没有记录" />
          <button v-if="timeline.types.value" type="button" class="quiet-button" @click="timeline.filter()">查看全部类型</button>
          <button v-if="timeline.stageId.value" type="button" class="quiet-button" @click="timeline.filterStage('')">查看全部阶段</button>
        </section>
        <div v-else ref="groupsElement" data-reading-list class="record-groups" role="region" aria-label="当日记录列表" tabindex="0">
          <section v-for="type in groups.filter(t => data!.pagination[t].total > 0)" :key="type" class="record-group" :class="type">
            <h2><RecordKind :type="type" /> <small>{{ data.pagination[type].total }} 条</small></h2>
            <div v-for="entry in data[groupKey[type]]" :key="entry.id" class="day-entry">
              <EntrySummary :entry="entry" :origin="route.fullPath" :data-reading-id="entry.type + entry.id"
                @click="visit.remember(entry.type + entry.id)" />
              <button type="button" class="quiet-button edit-entry"
                :aria-label="'编辑' + (entry.title || ENTRY_LABELS[type])" @click="openEditor(type, entry.id)">编辑</button>
            </div>
            <p v-if="!data[groupKey[type]].length" class="text-muted">这一页没有记录。</p>
            <TimelinePager :page="data.pagination[type]" :label="ENTRY_LABELS[type] + '分页'" @change="changeRecordPage(type, $event)" />
          </section>
        </div>
      </template>
    </ResourceState></div></div>
    <DayRecordDialog v-if="composing" :type="composing" :date="date" :day-label="dayHeading.monthDay"
      :record-id="editingId" :stage-id="timeline.stageId.value" @close="closeEditor" @saved="onSaved" @recheck="refreshRecords" />
  </div>
</template>

<style scoped>
.create-kinds { display:grid; gap:4px; }
.create-kinds button { display:flex; align-items:center; min-height:44px; padding:6px 10px; border:0; background:transparent; border-radius:var(--radius); }
.create-kinds button:is(:hover,:focus-visible) { background:var(--bg-soft); }
.create-kinds :deep(.kind) { font-size:14px; font-weight:500; gap:10px; }
.create-kinds :deep(.kind svg) { box-sizing:content-box; padding:5px; border-radius:7px; background:color-mix(in srgb,currentColor 10%,transparent); }
.saved-record { margin-top:12px; }
.saved-record a { display:block; }
.day-entry {
  display: grid;
  grid-template-columns: minmax(0, 1fr) auto;
  align-items: start;
  gap: 12px;
  margin-top: 6px;
  padding: 0 0 15px;
  border-bottom: 1px solid var(--line);
}
.day-page .record-group .day-entry:is(:hover, :has(:focus-visible)) {
  border-color: var(--accent);
  background: color-mix(in srgb, var(--accent-soft) 26%, var(--surface));
  box-shadow: none;
  transform: none;
}
.edit-entry { margin-top:6px; border-color:transparent; background:none; padding-inline:6px; color:var(--muted); }
.day-page { width: 100%; max-width: 1170px; }
.day-spread { display:grid; grid-template-columns:minmax(204px,.85fr) minmax(0,2.5fr); align-items:start; gap:clamp(18px,2.6vw,32px); padding:clamp(18px,2.8vw,36px); border:1px solid var(--line); background:linear-gradient(135deg,var(--surface),color-mix(in srgb,var(--accent-soft) 16%,var(--surface))); border-radius:24px; }
.day-heading p { font:600 14px/1.6 var(--font-sans); color:var(--warm); letter-spacing:.06em; }
.day-heading h1 { margin:12px 0 24px; font:500 clamp(72px,8vw,104px)/1.08 var(--font-numeral); letter-spacing:-.045em; }

.day-heading :deep(.popover-trigger) { background:var(--accent); color:var(--on-accent); border:none; min-height:44px; padding-inline:22px; border-radius:24px; font-weight:600; }
.day-content { min-width:0; border-inline-start:1px solid var(--line); padding-inline-start:clamp(18px,3vw,34px); }
.record-groups { display:grid; gap:20px; }
.day-content :deep(.timeline-filter) { margin-bottom:24px; }
.record-group h2 { display:flex; align-items:center; gap:9px; padding-top:6px; }
.record-group h2 :deep(.kind) { font-size:15px; gap:6px; }
.record-group small { font:var(--type-meta); color:var(--muted); }
.record-group :deep(.summary-row) { border:0; padding:14px 0 4px; }
.record-group :deep(.summary-row:hover) { background:transparent; }
.record-group :deep(.summary-row:hover h3) { text-decoration:underline; text-underline-offset:4px; }
.record-group :deep(h3) { font:var(--type-subtitle); }
.record-group :deep(.summary-snippet) { margin-top:6px; font:var(--type-body); color:var(--ink-2); }
.day-spread:has(.empty-day) { max-width: 820px; width: 100%; margin-inline: auto; align-items: center; }
.empty-day { display:grid; justify-items:center; padding-block:24px; }
.empty-day :deep(.collection-empty) { padding-block:26px 20px; }
@media (min-width:681px) and (min-height:620px) {
  .day-page {
    display:flex;
    flex-direction:column;
    min-height:0;
    padding-bottom:clamp(16px,3vh,32px);
  }
  .day-page :deep(.reading-nav), .day-content :deep(.timeline-filter) { flex:none; }
  .day-spread { min-height:0; grid-template-rows:minmax(0,1fr); }
  .day-content {
    display:flex;
    flex-direction:column;
    align-self:stretch;
    min-height:0;
  }
  .record-groups {
    min-height:0;
    overflow-y:auto;
    overscroll-behavior-y:contain;
    scrollbar-gutter:stable;
    padding-inline:4px;
    scroll-padding-block-start:3rem;
  }
  .record-group h2 {
    position:sticky;
    top:0;
    z-index:1;
    background:var(--surface);
  }
}
@media(max-width:680px) {
  .day-spread { grid-template-columns:1fr; }
  .day-heading { display:grid; grid-template-columns:1fr auto; align-items:center; gap:6px; }
  .day-heading p { font-size:12px; grid-column:1/-1; }
  .day-heading h1 { font-size:56px; margin:0; }
  .day-heading :deep(.popover-trigger) { padding-inline:14px; }
  .day-content { border:0; padding:0; }

}
</style>
