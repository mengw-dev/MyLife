<script setup lang="ts">
import { computed, defineAsyncComponent, nextTick, onScopeDispose, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { Filter, Reading } from '@element-plus/icons-vue'
import { bookInMotion } from '@/modules/yearbook/turnState'
import { useDayPagination } from '../composables/useDayPagination'
import { ElMessage } from 'element-plus'
import { parseDateKey, todayKey } from '@/shared/utils/date'
import { hasUnsavedChanges } from '@/shared/composables/useUnsavedGuard'
import AppPopover from '@/shared/components/AppPopover.vue'
import ResourceState from '@/shared/components/ResourceState.vue'
import CollectionEmpty from '@/shared/components/CollectionEmpty.vue'
import RecordKind from '@/shared/components/RecordKind.vue'
import DateField from '@/shared/components/DateField.vue'
import AppDialog from '@/shared/components/AppDialog.vue'
import { useBookmarks } from '@/modules/yearbook/reading'
import { useJourneyMotion } from '../composables/useJourneyPreferences'
import { useReadingModes } from '@/modules/yearbook/readingModes'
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
const store = useTimelineStore()
const reading = useReadingModes()
const animateJourney = useJourneyMotion(reading)
const book = computed(() => reading.bookFor(route.query.source))
const desktop = typeof window !== 'undefined' && window.matchMedia?.('(min-width:900px)')
const wide = ref(!!desktop && desktop.matches)
if (desktop) {
  const resize = () => { wide.value = desktop.matches }
  desktop.addEventListener('change', resize)
  onScopeDispose(() => desktop.removeEventListener('change', resize))
}
const spread = computed(() => book.value && wide.value)
const DiaryEditor = defineAsyncComponent(() => import('@/modules/diary/views/DiaryEditorView.vue'))
const DayRecordDialog = defineAsyncComponent(() => import('../components/DayRecordDialog.vue'))
const composing = ref<EntryType>()
const editingId = ref<string>()
const editorReady = ref(false)
const inlineId = computed(() => composing.value === 'diary' ? editingId.value : undefined)
const {
  date, timeline, origin, index, page, temporary, resume, adjacent, jump, requested, outside, surface,
  data, loading, previewing, error, retry, focused, visit, select, goBack, singleLink, filter, swipeStart, swipeEnd,
} = useDayBook()
const { reader, paper, part, parts, writing, turnPart, onFocus, resetPosition } = useDayPagination(book, focused, inlineId)
const hasPreviousPart = computed(() => part.value > 0)
const hasNextPart = computed(() => part.value + 1 < parts.value)

function turn(delta: number) {
  if (!delta || bookInMotion.value || composing.value || writing.value) return
  if (turnPart(delta)) return
  const target = delta < 0 ? adjacent.value.prev : adjacent.value.next
  if (target) void select(target, false, undefined, book.value && delta < 0)
}

async function filterBook(types?: string, clearStage = false) {
  if (!await filter(types, clearStage)) resetPosition()
}

const day = parseDateKey(date)
const weekday = day.toLocaleDateString('zh-CN', { weekday: 'long' })
const monthDay = (day.getMonth() + 1) + '月' + day.getDate() + '日'
const bookmarks = useBookmarks()
const { closeBook } = useDayTurns(surface, () => page.value, () => index.dates.value)
const total = computed(() => index.dates.value.length)
const filtered = computed(() => !!(timeline.types.value || timeline.stageId.value))
const showFilter = computed(() => !temporary.value && (filtered.value ||
  new Set(data.value?.entries.map(row => row.type)).size > 1))
const pageNumberOpen = ref(false)
const previewDate = (value?: string) => value ? value.slice(5).replace('-', '/') : ''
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
  if (type === 'diary' && !id) {
    void router.push({ name: 'library-new', query: {
      back: route.fullPath, recordDate: date, stageId: timeline.stageId.value,
    } })
    return
  }
  editingId.value = id
  composing.value = type
}

function closeEditor() {
  editorReady.value = false
  composing.value = undefined
  editingId.value = undefined
}

function showPageNumber() {
  jump.value = page.value ? String(page.value) : ''
  pageNumberOpen.value = true
}

function jumpToPage() {
  if (!requested.value) return
  pageNumberOpen.value = false
  void select(requested.value, outside.value)
}
</script>

<template>
  <div class="day-page" :class="book ? 'yearbook-frame' : 'app-page simple'">
    <nav :inert="!!inlineId" class="book-nav" aria-label="阅读导航">
      <button type="button" @click="goBack">← {{ origin?.label || '返回长卷' }}</button>
      <div class="calendar-nav">
        <DateField label="选择日期" required inline :model-value="date" @update:model-value="select($event)" />
      </div>
      <div v-if="book" class="book-actions">
        <AppPopover v-if="!temporary" title="按记录类型筛选" :width="352" :class="{ filtered }">
          <template #trigger><Filter width="16" height="16" aria-hidden="true" /><span>{{ filtered ? '已筛选' : '筛选' }}</span></template>
          <template #default="{ close }">
            <TimelineFilter :types="timeline.types.value" @change="close(); filterBook($event)" />
            <button v-if="timeline.stageId.value" type="button" @click="close(); filterBook(timeline.types.value, true)">查看全部阶段</button>
          </template>
        </AppPopover>
        <button type="button" class="close-yearbook" :aria-label="animateJourney ? '合上年鉴' : '查看封面'" @click="closeBook">
          <Reading width="18" height="18" aria-hidden="true" /><span>{{ animateJourney ? '合上年鉴' : '查看封面' }}</span>
        </button>
      </div>
    </nav>
    <section ref="surface" class="day-spread" :class="{ 'yearbook-spread': book }" :style="thickness" :data-page="page" :data-total="total"
      aria-label="正文书页" data-yearbook-page :data-printing="loading || undefined" @touchstart.passive="!composing && swipeStart($event)" @touchend.passive="!composing && turn(swipeEnd($event) ?? 0)"
      @touchcancel.passive="swipeEnd">
      <div ref="reader" data-reading-list class="day-scroll" role="region" aria-label="当日记录" tabindex="0">
        <header class="day-heading" :inert="!!inlineId">
          <h1>
            <time :datetime="date" :aria-label="monthDay">{{ date.slice(-2) }}</time>
            <span>{{ day.getFullYear() }} 年 {{ day.getMonth() + 1 }} 月<small>{{ weekday }}{{ date > todayKey() ? ' · 未来日期' : '' }}</small></span>
          </h1>
          <TimelineFilter v-if="!book && showFilter && !timeline.stageId.value" :types="timeline.types.value" @change="filter($event)" />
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
        <div v-if="temporary && filtered" class="scope" :inert="!!inlineId" role="status">
          正在临时查看全书
          <button type="button" class="quiet-button" @click="select(resume)">返回原筛选</button>
        </div>
        <div v-else-if="!book && showFilter && timeline.stageId.value" class="scope" :inert="!!inlineId">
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
            <div v-if="data.entries.length" ref="paper" class="day-window" @focusin="onFocus">
              <div class="day-content" :inert="previewing" :class="{ single: data.entries.length === 1, paired: spread && data.entries.length === 2 }">
                <template v-for="(entry, position) in data.entries" :key="focusKey(entry)">
                  <DiaryEditor v-if="inlineId && entry.type === 'diary' && inlineId === entry.id"
                    :inline-id="inlineId" :spread="spread && data.entries.length !== 2"
                    @ready="editorReady = true" @close="closeEditor" @saved="onSaved" />
                  <DayLeaf v-show="!editorReady || entry.type !== 'diary' || inlineId !== entry.id"
                    :inert="!!inlineId" :row="entry" :preload="position < 2" :book="book" :simple="!spread" :focused="focused === focusKey(entry)"
                    :bookmarks="bookmarks" :single-link="singleLink(entry)" @remember="visit.remember(focusKey(entry))"
                    @edit="openEditor(entry.type, entry.id)" @reload="retry" />
                </template>
              </div>
            </div>
            <p v-if="previewing" role="status">正在展开当天其余记录…</p>
          </template>
        </ResourceState>
      </div>
    </section>
    <footer :inert="!!inlineId || writing" class="page-nav" aria-label="翻阅有记录的日期">
      <button class="page-turn previous" type="button" :disabled="!hasPreviousPart && !adjacent.prev"
        :title="hasPreviousPart ? '翻阅当天记录' : '翻到前一个有记录的日期'" @click="turn(-1)">
        <span class="page-chevron" aria-hidden="true">‹</span>
        <span>{{ book ? '上一页' : '上个记录日' }}<small v-if="hasPreviousPart">当天</small><time v-else-if="adjacent.prev" :datetime="adjacent.prev" :title="adjacent.prev">{{ previewDate(adjacent.prev) }}</time></span>
      </button>
      <div class="folio-number">
        <span v-if="!book && !index.error.value">{{ monthDay }}</span>
        <template v-else-if="index.error.value">
          <span role="status">页码暂不可用</span>
          <button class="folio-action" type="button" @click="index.retry">重试</button>
        </template>
        <span v-else-if="index.loading.value" role="status">正在读取页码</span>
        <template v-else-if="total">
          <div class="folio-label">
            <span v-if="page">第 <strong>{{ page }}</strong> 页</span>
            <span v-else>空白日</span>
          </div>
          <div class="folio-tools">
            <small v-if="parts > 1" class="part" aria-live="polite">当日 {{ part + 1 }}/{{ parts }}</small>
            <small v-else-if="page === total">末页</small>
            <small v-else>共 {{ total }} 页</small>
            <button v-if="total > 1 || !page" class="folio-action folio-entry" type="button" aria-haspopup="dialog"
              aria-label="跳至年鉴页码" :aria-expanded="pageNumberOpen" @click="showPageNumber">跳页</button>
          </div>
        </template>
        <span v-else>年鉴还没有正文</span>
      </div>
      <button class="page-turn next" type="button" :disabled="!hasNextPart && !adjacent.next"
        :title="hasNextPart ? '翻阅当天记录' : '翻到下一个有记录的日期'" @click="turn(1)">
        <span>{{ book ? '下一页' : '下个记录日' }}<small v-if="hasNextPart">当天</small><time v-else-if="adjacent.next" :datetime="adjacent.next" :title="adjacent.next">{{ previewDate(adjacent.next) }}</time></span>
        <span class="page-chevron" aria-hidden="true">›</span>
      </button>
    </footer>
    <AppDialog :visible="pageNumberOpen" title="跳至年鉴页码" width="350px" @close="pageNumberOpen = false">
      <form class="jump-form" @submit.prevent="jumpToPage">
        <label>页码 <input v-model="jump" placeholder="输入页码" inputmode="numeric"
          autocomplete="off" maxlength="8"> <small>共 {{ total }} 页</small></label>
        <p v-if="outside" role="status">该页不在当前筛选范围内，可临时查看。</p>
        <p v-else-if="jump && !requested" role="status">请输入 1 至 {{ total }} 的整数。</p>
        <p v-else-if="requested" class="jump-date">日期：{{ requested }}</p>
        <button type="submit" class="primary-link" :disabled="!requested">{{ outside ? '临时查看' : '翻到这一页' }}</button>
      </form>
    </AppDialog>
    <DayRecordDialog v-if="composing && composing !== 'diary'" :type="composing" :date="date" :day-label="monthDay"
      :record-id="editingId" :stage-id="timeline.stageId.value" @close="closeEditor" @saved="onSaved" @recheck="store.invalidateTimelineData()" />
  </div>
</template>

<style scoped>
.day-page.simple { width:100%; min-width:0; max-width:940px; padding-block:10px 24px; }
.yearbook-frame .book-nav { margin-bottom:var(--book-gap); }
.yearbook-frame .page-nav { border:0; background:none; padding-inline:2px; }
.day-page .folio-tools { margin:0; }
.book-nav,.calendar-nav,.day-heading,.scope { display:flex; align-items:center; flex-wrap:wrap; gap:6px; justify-content:space-between; }
.book-nav { margin-bottom:12px; }
.book-nav button,.calendar-nav button,.create-kinds button {
  min-height:42px; padding:5px 10px; background:transparent; border:0; border-radius:8px; font:var(--type-meta); color:var(--ink-2);
}
.book-nav button:enabled:hover,.create-kinds button:enabled:hover { color:var(--accent-deep); background:var(--bg-soft); }
button:disabled { opacity:.45; }
.book-nav .close-yearbook { color:var(--muted); }
.calendar-nav :deep(.date-trigger.inline) { padding:0; font-size:14px; color:var(--warm); }
.day-spread {
  --gutter:clamp(58px,7vw,94px);
  --margin:clamp(24px,4.6vw,68px);
}
.day-scroll { padding:clamp(12px,2vh,24px) var(--margin) 16px; min-width:0; scrollbar-width:thin; scrollbar-color:var(--line-strong) transparent; }
/* 书页内的吸底操作栏在按钮四周保留等量底色。 */
.yearbook-spread :deep(.diary-form.inline .form-actions) {
  padding:8px;
  padding-bottom:max(8px,env(safe-area-inset-bottom));
  border:1px solid var(--line);
  border-radius:12px;
}
.day-heading h1 { display:flex; gap:14px; align-items:center; font:600 16px/1.5 var(--font-serif); }
.day-heading time { font:500 clamp(54px,6vw,86px)/1.05 var(--font-numeral); letter-spacing:-.05em; }
.day-heading :deep(.timeline-filter) { padding:4px 0; }
@media(max-width:899px) {
  .day-heading :deep(.timeline-filter) { order:3; width:100%; }
}
.day-heading small { display:block; font:var(--type-meta); color:var(--warm); }
.day-heading :deep(.popover-trigger) { color:var(--accent-deep); background:none; border-radius:24px; }
.create-kinds { display:grid; gap:4px; }
.create-kinds button { text-align:left; }
.scope { color:var(--muted); padding-block:10px; font:var(--type-meta); }
.page-nav {
  display:grid; grid-template-columns:minmax(0,1fr) auto minmax(0,1fr); align-items:center;
  gap:clamp(4px,1.5vw,20px); min-height:64px; padding:6px 18px;
  border-top:1px solid var(--line); color:var(--muted); background:var(--paper-stock);
  border-radius:0 0 10px 10px; font:var(--type-meta);
}
.page-nav button { min-height:44px; border:0; padding:4px 8px; background:none; color:var(--ink-2); border-radius:8px; }
.page-nav button:is(:hover,:focus-visible):enabled { color:var(--accent-deep); background:var(--bg-soft); }
.page-turn { display:flex; align-items:center; gap:8px; justify-self:start; text-align:left; white-space:nowrap; }
.page-turn.next { justify-self:end; text-align:right; }
.page-chevron { font:22px/1 var(--font-serif); color:var(--warm); }
.page-turn time,.page-turn small { display:block; font:11px/1.4 var(--font-sans); font-variant-numeric:tabular-nums; color:var(--muted); }
.folio-number { display:flex; align-items:center; justify-content:center; gap:14px; text-align:center; font-variant-numeric:tabular-nums; }
.folio-label { display:flex; align-items:center; gap:7px; white-space:nowrap; }
.folio-label span { color:var(--warm); font:15px/1.5 var(--font-serif); }
.folio-label strong { font:600 18px/1.3 var(--font-serif); font-variant-numeric:lining-nums tabular-nums; }
.folio-tools { display:flex; gap:12px; align-items:center; white-space:nowrap; }
.folio-tools small { font:var(--type-meta); }
.page-nav .folio-entry {
  padding:4px 12px; border:1px solid var(--line-strong); min-height:34px;
  font:var(--type-meta); color:var(--accent-deep); border-radius:20px;
}
@media(max-width:560px) {
  .folio-number { gap:6px; }
  .folio-tools { display:contents; }
  .folio-tools small { display:none; }
  .page-nav .page-turn { gap:3px; padding-inline:2px; }
  .page-nav .folio-entry { padding-inline:8px; }
  .folio-label span { font-size:13px; }
  .folio-label strong { font-size:15px; }
}
@media(max-width:360px) {
  .folio-number { flex-direction:column; gap:0; }
  .page-nav .folio-entry { min-height:28px; }
}
.jump-form { display:grid; gap:14px; justify-items:center; font:var(--type-meta); }
.jump-form label { display:flex; flex-wrap:wrap; gap:8px; align-items:center; }
.jump-form input { width:92px; min-height:44px; background:var(--bg); color:var(--ink); padding:9px; border:1px solid var(--line-strong); border-radius:7px; font-size:16px; }
.jump-form .jump-date { color:var(--muted); }
@media(min-width:900px) {
  .paired { display:grid; grid-template-columns:repeat(2,minmax(0,1fr)); gap:var(--gutter); align-items:start; }
  .day-scroll { scrollbar-gutter:stable both-edges; }
  .page-nav { background:none; }
  .folio-number:has(.folio-label) { display:grid; grid-template-columns:repeat(2,minmax(144px,auto)); gap:30px; }
  .folio-label { justify-self:end; }
  .folio-tools { justify-self:start; }
  .day-scroll :deep(.collection-empty), .day-scroll > :deep(.resource-state),
  .scope :deep(.timeline-filter) { max-width:calc(50% - var(--gutter) / 2); }
}
@media(min-width:681px) and (min-height:620px) {
  .day-page.simple { display:flex; flex-direction:column; min-height:0; }
  .day-spread { display:flex; flex-direction:column; flex:1; min-height:0; }
  .day-scroll { display:flex; flex-direction:column; container-type:size; overflow-y:auto; min-height:0; flex:1; overscroll-behavior-y:contain; }
  .day-scroll > * { flex:none; }
  .day-scroll .single { display:grid; grid-template-columns:minmax(0,1fr); flex:1 0 auto; }
  @media(min-width:900px) {
    .day-scroll .paired { align-items:stretch; flex:1 0 auto; }
  }
  .page-nav { flex:none; }
  @container (height < 490px) {
    .day-heading time { font-size:54px; }
    .day-scroll :deep(.day-leaf h2) { font-size:24px; margin-block:2px 8px; }
    .day-scroll :deep(.text p:last-child) { margin-bottom:8px; }
  }
}
@media(max-width:680px) {
  .day-page.simple { padding-inline:12px; }
  .day-spread { --margin:16px; }
  .simple .calendar-nav { order:3; width:100%; justify-content:center; }
  .yearbook-frame .book-nav { flex-wrap:nowrap; }
  .book-nav button { font-size:13px; padding-inline:3px; }
  .calendar-nav :deep(.date-trigger.inline) { font-size:13px; gap:4px; }
  .yearbook-frame .page-nav { align-self:start; min-height:66px; margin-top:6px; background:var(--bg); border-radius:14px; }
  .book-nav { gap:0; margin-bottom:5px; }
  .page-nav { position:sticky; bottom:0; padding:4px 7px max(4px,env(safe-area-inset-bottom)); gap:3px; z-index:2; }
  .day-spread:has(.inline-editor) + .page-nav { position:static; }
  .page-nav button,.calendar-nav button { font-size:13px; padding-inline:5px; }
  .day-heading h1 { font-size:14px; gap:6px; }
  .day-heading :deep(.popover-trigger) { padding-inline:8px; font-size:13px; }
  .day-scroll { padding-bottom:12px; }
  .day-scroll :deep(.day-leaf:last-child) { padding-bottom:12px; }
}
@media (max-width:680px), (max-height:619px) {
  .day-spread { min-width:0; }
}
@media (max-width:352px) {
  .calendar-nav :deep(svg) { display:none; }
  .day-heading time { font-size:44px; }
  .day-scroll :deep(.day-leaf) { padding-top:8px; }
  .day-scroll :deep(.day-leaf h2) { margin-block:2px 8px; }
  .day-scroll :deep(.afterthoughts:not(:has(article))) { margin-top:6px; padding-top:0; }
}
.day-page.simple .day-spread { position:relative; isolation:isolate; border:1px solid var(--line); box-shadow:0 14px 38px #180e231a, inset 0 1px 0 var(--line); background:var(--sheet); border-radius:var(--radius); }
.simple .day-scroll { background:none; }
.simple .day-scroll > :deep(.resource-state) { max-width:none; }
.page-nav[inert] .page-turn { opacity:.55; }

.yearbook-frame .book-nav { display:grid; grid-template-columns:1fr auto 1fr; }
.yearbook-frame .book-nav > button { justify-self:start; }
.book-actions,.book-actions :deep(.popover-trigger),.book-nav .close-yearbook {
  display:flex; align-items:center; justify-content:flex-end; gap:6px; font:var(--type-meta);
}
.book-actions :deep(.popover-trigger) { border:0; background:transparent; }
.book-actions :deep(.filtered .popover-trigger) { color:var(--warm); background:var(--bg-soft); }
.book-actions :deep(.popover-trigger:hover) { color:var(--accent-deep); }
.book-actions :deep(.timeline-filter) { display:grid; grid-template-columns:1fr 1fr; }
.day-window { display:contents; }
.day-spread.yearbook-spread { display:flex; flex-direction:column; min-height:0; }
.yearbook-spread .day-scroll {
  display:flex; flex-direction:column; container-type:size; flex:1; min-height:0; overflow:clip;
}
.yearbook-spread .day-scroll > * { flex:none; }
.yearbook-spread .day-scroll:has(.inline-editor, .afterthoughts form, .collection-empty) { overflow:auto; }
.day-scroll .day-window[data-paginated] { display:block; margin-top:8px; overflow:clip; min-height:0; flex:1 1 0; }
.day-window[data-paginated] .day-content {
  display:block; height:100%; column-fill:auto; column-count:1; column-gap:var(--gutter);
  transform:translateX(var(--offset-x,0px));
}
@media(min-width:900px) {
  .day-window[data-paginated] .day-content { column-count:2; }
}
@media(max-width:560px) {
  .book-nav > button { white-space:nowrap; }
  .book-nav .close-yearbook span { display:none; }
  .book-nav .close-yearbook { justify-content:center; width:36px; }
  .book-actions { gap:0; }
  .book-actions :deep(.popover-trigger) { padding-inline:4px; gap:3px; font-size:12px; }
  .folio-tools .part { display:block; font-size:11px; }
  .folio-number:has(.part) { display:grid; grid-template-columns:auto auto; gap:0 6px; }
  .folio-number:has(.part) .folio-entry { grid-column:2; grid-row:1/3; }
}
@media(max-width:360px) {
  .book-actions :deep(.popover-trigger span) { position:absolute; clip-path:inset(50%); }
  .book-actions :deep(.popover-trigger) { width:34px; justify-content:center; }
}
</style>
