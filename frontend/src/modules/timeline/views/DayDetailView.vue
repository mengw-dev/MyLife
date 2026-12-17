<script setup lang="ts">
import { computed, defineAsyncComponent, nextTick, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { useAuthStore } from '@/stores/auth'
import { parseDateKey, todayKey } from '@/shared/utils/date'
import { hasUnsavedChanges } from '@/shared/composables/useUnsavedGuard'
import AppPopover from '@/shared/components/AppPopover.vue'
import ResourceState from '@/shared/components/ResourceState.vue'
import CollectionEmpty from '@/shared/components/CollectionEmpty.vue'
import RecordKind from '@/shared/components/RecordKind.vue'
import DateField from '@/shared/components/DateField.vue'
import { cloudDiaryAvailable } from '@/modules/diary/api/diaryDraft.api'
import { draftKey } from '@/modules/diary/draft'
import { useBookmarks } from '@/modules/yearbook/reading'
import { useDayTurns } from '@/modules/yearbook/useDayTurns'
import { paperDepth } from '@/modules/yearbook/turnGeometry'
import { useDayBook } from '../composables/useDayBook'
import { focusKey, type DayFocus } from '../utils/dayBook'
import { useTimelineStore } from '../stores/timeline'
import { ENTRY_TYPES, type EntryType } from '../types/timeline'
import TimelineFilter from '../components/TimelineFilter.vue'
import DayLeaf from '../components/DayLeaf.vue'

const route = useRoute()
const router = useRouter()
const auth = useAuthStore()
const store = useTimelineStore()
const DayRecordDialog = defineAsyncComponent(() => import('../components/DayRecordDialog.vue'))
const composing = ref<EntryType>()
const editingId = ref<string>()
const {
  date, timeline, origin, index, page, temporary, resume, adjacent, jump, requested, outside, surface,
  data, loading, error, retry, focused, visit, select, goBack, singleLink, filter, dayStep, swipeStart, swipeEnd,
} = useDayBook()
const day = parseDateKey(date)
const weekday = day.toLocaleDateString('zh-CN', { weekday: 'long' })
const monthDay = (day.getMonth() + 1) + '月' + day.getDate() + '日'
const bookmarks = useBookmarks()
const { closeBook } = useDayTurns(surface, () => page.value, () => index.dates.value)
const total = computed(() => index.dates.value.length)
const filtered = computed(() => !!(timeline.types.value || timeline.stageId.value))
const showFilter = computed(() => !temporary.value && (filtered.value ||
  new Set(data.value?.entries.map(row => row.type)).size > 1))
const thickness = computed(() => ({
  '--stack-left': paperDepth(page.value ? page.value - 1 : 0) + 'px',
  '--stack-right': paperDepth(page.value ? total.value - page.value : 0) + 'px',
}))

async function onSaved(entry: DayFocus & { date: string }) {
  closeEditor()
  await nextTick()
  const outside = !!timeline.stageId.value || (!!timeline.types.value && !timeline.types.value.split(',').includes(entry.type))
  await select(entry.date, temporary.value || outside, entry)
  store.invalidateTimelineData()
}

function openEditor(type: EntryType, id?: string) {
  if (hasUnsavedChanges()) {
    ElMessage.info('请先保存或取消正在写的「后来」。')
    return
  }
  if (type === 'diary' && cloudDiaryAvailable && auth.user && !auth.user.trial) {
    // 旧日视图草稿及保存回执继续走原弹窗，避免丢失本标签页已存在的输入。
    const localKey = draftKey(auth.user.id, id ? 'edit.' + id : 'new.' + date)
    let hasLegacyDraft = false
    if (!id) {
      try {
        hasLegacyDraft = !!(sessionStorage.getItem(localKey) || sessionStorage.getItem(localKey + ':pending-create'))
      } catch { /* Browser storage is optional. */ }
    }
    if (!hasLegacyDraft) {
      void router.push(id
        ? { name: 'manage-diary-edit', params: { id }, query: { back: route.fullPath } }
        : { name: 'manage-diary-new', query: { back: route.fullPath, recordDate: date, stageId: timeline.stageId.value } })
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

function jumpToPage(close: () => void) {
  if (!requested.value) return
  void select(requested.value, outside.value)
  jump.value = ''
  close()
}
</script>

<template>
  <div class="app-page day-page">
    <nav class="book-nav" aria-label="阅读导航">
      <button type="button" @click="goBack">← {{ origin?.label || '返回长卷' }}</button>
      <div class="calendar-nav">
        <button type="button" :disabled="date === '1000-01-01'" @click="dayStep(-1)">‹ 前一天</button>
        <DateField label="选择日期" required inline :model-value="date" @update:model-value="select($event)" />
        <button type="button" :disabled="date === '9999-12-31'" @click="dayStep(1)">后一天 ›</button>
      </div>
      <button type="button" class="close-yearbook" @click="closeBook">合上年鉴</button>
    </nav>
    <section ref="surface" class="day-spread" :style="thickness" :data-page="page" :data-total="total"
      aria-label="正文书页" data-yearbook-page @touchstart.passive="swipeStart" @touchend.passive="swipeEnd"
      @touchcancel.passive="swipeEnd">
      <div data-reading-list class="day-scroll" role="region" aria-label="当日记录" tabindex="0">
        <header class="day-heading">
          <h1>
            <time :datetime="date" :aria-label="monthDay">{{ date.slice(-2) }}</time>
            <span>{{ day.getFullYear() }} 年 {{ day.getMonth() + 1 }} 月<small>{{ weekday }}{{ date > todayKey() ? ' · 未来日期' : '' }}</small></span>
          </h1>
          <AppPopover title="添加记录" :width="210">
            <template #trigger>＋ 添加记录</template>
            <template #default="{ close }">
              <div class="create-kinds">
                <button v-for="type in ENTRY_TYPES" :key="type" type="button" :disabled="hasUnsavedChanges()"
                  @click="close(); openEditor(type)"><RecordKind :type="type" /></button>
              </div>
            </template>
          </AppPopover>
        </header>
        <div v-if="temporary && filtered" class="scope" role="status">
          正在临时查看全书
          <button type="button" class="quiet-button" @click="select(resume)">返回原筛选</button>
        </div>
        <div v-else-if="showFilter" class="scope">
          <TimelineFilter :types="timeline.types.value" @change="filter($event)" />
          <button v-if="timeline.stageId.value" type="button" class="quiet-button" @click="filter(timeline.types.value, true)">查看全部阶段</button>
        </div>
        <ResourceState :loading="loading" :error="error" :label="'正在打开 ' + date + '…'" @retry="retry">
          <template v-if="data">
            <p v-if="data.note" role="status">{{ data.note }}</p>
            <template v-if="!data.entries.length">
              <CollectionEmpty v-if="filtered && !temporary" compact filtered title="当前筛选下没有记录" />
              <CollectionEmpty v-else compact illustration="house" title="这一天还没有记录" />
            </template>
            <DayLeaf v-for="entry in data.entries" :key="focusKey(entry)" :row="entry" :focused="focused === focusKey(entry)"
              :bookmarks="bookmarks" :single-link="singleLink(entry)" @remember="visit.remember(focusKey(entry))"
              @edit="openEditor(entry.type, entry.id)" @reload="retry" />
          </template>
        </ResourceState>
      </div>
      <footer class="page-nav" aria-label="翻阅有记录的日期">
        <button type="button" :disabled="!adjacent.prev" @click="select(adjacent.prev)">‹ 上一页</button>
        <button v-if="index.error.value" type="button" @click="index.retry">重新读取页码</button>
        <span v-else-if="index.loading.value" role="status">正在编页…</span>
        <AppPopover v-else-if="total" title="跳到全书页码" :width="284">
          <template #trigger>{{ page ? '第 ' + page + ' / ' + total + ' 页' : '空白日 · 跳页' }}</template>
          <template #default="{ close }">
            <form class="jump-form" @submit.prevent="jumpToPage(close)">
              <label>第 <input v-model="jump" placeholder="页码" inputmode="numeric" maxlength="8" aria-label="全书页码"> / {{ total }} 页</label>
              <small v-if="outside" role="status">该页不在当前筛选范围内，查看后可返回。</small>
              <small v-else-if="jump && !requested" role="alert">请输入 1 至 {{ total }} 的整数。</small>
              <button type="submit" class="primary-link" :disabled="!requested">{{ outside ? '临时查看' : '翻到这一页' }}</button>
            </form>
          </template>
        </AppPopover>
        <span v-else>未编页</span>
        <button type="button" :disabled="!adjacent.next" @click="select(adjacent.next)">下一页 ›</button>
      </footer>
    </section>
    <DayRecordDialog v-if="composing" :type="composing" :date="date" :day-label="monthDay"
      :record-id="editingId" :stage-id="timeline.stageId.value" @close="closeEditor" @saved="onSaved" @recheck="store.invalidateTimelineData()" />
  </div>
</template>

<style scoped>
.day-page { width:100%; min-width:0; max-width:1280px; padding-block:10px 24px; }
.book-nav,.calendar-nav,.page-nav,.day-heading,.scope { display:flex; align-items:center; flex-wrap:wrap; gap:6px; justify-content:space-between; }
.book-nav { margin-bottom:12px; }
.book-nav button,.calendar-nav button,.page-nav button,.create-kinds button {
  min-height:42px; padding:5px 10px; background:transparent; border:0; border-radius:8px; font:var(--type-meta); color:var(--ink-2);
}
.book-nav button:enabled:hover,.page-nav button:enabled:hover,.create-kinds button:enabled:hover { color:var(--accent-deep); background:var(--bg-soft); }
button:disabled { opacity:.45; }
.book-nav .close-yearbook { color:var(--muted); }
.calendar-nav :deep(.date-trigger.inline) { padding:0; font-size:14px; color:var(--warm); }
.day-spread {
  --gutter:clamp(58px,7vw,94px);
  --margin:clamp(24px,4.6vw,68px);
  --leaf-color:color-mix(in srgb,var(--surface) 97%,var(--warm));
  position:relative; isolation:isolate; border:1px solid var(--line); border-radius:10px 14px 14px 10px;
  background-color:var(--leaf-color); background-image:var(--texture);
  box-shadow:0 14px 38px #180e231a, inset 0 1px 0 var(--line);
}
.day-spread::before,.day-spread::after {
  content:''; position:absolute; top:4px; bottom:3px; z-index:-1; pointer-events:none;
  background:repeating-linear-gradient(90deg,var(--line-strong) 0 1px,transparent 1px 3px),var(--leaf-color);
  border-radius:6px; box-shadow:0 5px 9px #1d132336;
}
.day-spread::before { width:var(--stack-left); right:100%; transform:skewY(-10deg); }
.day-spread::after { width:var(--stack-right); left:100%; transform:skewY(10deg); }
.day-scroll { padding:clamp(12px,2vh,30px) var(--margin) 16px; min-width:0; }
.day-heading h1 { display:flex; gap:14px; align-items:center; font:600 16px/1.5 var(--font-serif); }
.day-heading time { font:500 clamp(54px,6vw,86px)/1.05 var(--font-numeral); letter-spacing:-.05em; }
.day-heading small { display:block; font:var(--type-meta); color:var(--warm); }
.day-heading :deep(.popover-trigger) { color:var(--accent-deep); background:none; border-radius:24px; }
.create-kinds { display:grid; gap:4px; }
.create-kinds button { text-align:left; }
.scope { color:var(--muted); padding-block:10px; font:var(--type-meta); }
.page-nav { padding:7px var(--margin); border-top:1px solid var(--line); color:var(--muted); font:var(--type-meta); }
.page-nav :deep(.popover-trigger) { border:0; font:600 14px/1.3 var(--font-serif); background:var(--leaf-color); color:var(--warm); }
.jump-form { display:grid; gap:12px; justify-items:center; }
.jump-form input { width:90px; background:var(--bg); color:var(--ink); padding:9px; border:1px solid var(--line-strong); border-radius:6px; }
@media(min-width:900px) {
  .day-scroll {
    background:linear-gradient(90deg,transparent 46%,#331d1105 48%,#1e0d0826 49.95%,#fffbef15 50.15%,#25140512 51%,transparent 54%);
    scrollbar-gutter:stable both-edges;
  }
  .day-scroll :deep(.collection-empty), .day-scroll > :deep(.resource-state),
  .scope :deep(.timeline-filter) { max-width:calc(50% - var(--gutter) / 2); }
}
@media(min-width:681px) and (min-height:620px) {
  .day-page { display:flex; flex-direction:column; min-height:0; }
  .day-spread { display:flex; flex-direction:column; flex:1; min-height:0; }
  .day-scroll { overflow-y:auto; min-height:0; flex:1; overscroll-behavior-y:contain; }
  .page-nav { flex:none; }
}
@media(max-width:680px) {
  .day-page { padding-inline:12px; }
  .day-spread { --margin:16px; }
  .day-spread::before,.day-spread::after { max-width:8px; }
  .calendar-nav { order:3; width:100%; justify-content:center; }
  .book-nav { gap:0; margin-bottom:5px; }
  .page-nav { position:sticky; bottom:0; justify-content:space-around; background:var(--leaf-color); padding:5px 2px; gap:0; z-index:2; }
  .page-nav button,.calendar-nav button,.page-nav :deep(.popover-trigger) { font-size:13px; padding-inline:5px; }
  .day-heading h1 { font-size:14px; gap:6px; }
  .day-heading :deep(.popover-trigger) { padding-inline:8px; font-size:13px; }
  .day-scroll { padding-bottom:30px; }
}
</style>
