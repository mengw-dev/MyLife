<script setup lang="ts">
import { useResource } from '@/shared/composables/useResource'
import { yearbookApi, type Cover } from '@/modules/yearbook/api/yearbook.api'
import BookOpening from '@/modules/yearbook/components/BookOpening.vue'
import ReadingMode from '@/modules/yearbook/components/ReadingMode.vue'
import { useReadingModes } from '@/modules/yearbook/readingModes'
import { useCoverPreference } from '@/modules/yearbook/coverPreference'
import { useBookmarks } from '@/modules/yearbook/reading'
import { bindBookPages, takeCover } from '@/modules/yearbook/turnState'
import { usePageIndex } from '@/modules/yearbook/pageIndex'
import { Reading, Notebook } from '@element-plus/icons-vue'
import TimelineScenePicker from '../components/TimelineScenePicker.vue'
import { computed, defineAsyncComponent, nextTick, onBeforeUnmount, onMounted, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { useAuthStore } from '@/stores/auth'
import type { LifeStage } from '@/shared/types/entities'
import { todayKey } from '@/shared/utils/date'
import { useUnsavedGuard } from '@/shared/composables/useUnsavedGuard'
import AppDialog from '@/shared/components/AppDialog.vue'
import CurvedJourney from '../components/CurvedJourney.vue'
import JourneyMemory from '../components/JourneyMemory.vue'
import JourneyOptions from '../components/JourneyOptions.vue'
import JourneyEvents from '../components/JourneyEvents.vue'
import JourneyHelp from '../components/JourneyHelp.vue'
import { useBookArrival } from '../composables/useBookArrival'
import { useJourneyCamera } from '../composables/useJourneyCamera'
import { useJourneyData } from '../composables/useJourneyData'
import { useJourneyLocation } from '../composables/useJourneyLocation'
import { journeyReduced, takeSceneMotionHint, useJourneyMotion } from '../composables/useJourneyPreferences'
import { useTimeline } from '../composables/useTimeline'
import { useTimelineStore } from '../stores/timeline'
import { calendar, cameraForDate, dateKey, dayNumber, detailLevel, insidePeriod, overviewCamera, period, type CameraPosition, type TimeTick } from '../utils/journeyTime'

const router = useRouter(), route = useRoute(), auth = useAuthStore(), store = useTimelineStore(), timeline = useTimeline()
const MemoryPicker = defineAsyncComponent(() => import('@/modules/yearbook/components/MemoryPicker.vue'))
const page = ref<HTMLElement>()
// 路由守卫会给首页补上上次位置。只看最初入口，以免遮住带日期或筛选的直达链接。
const reading = useReadingModes()
const { takeFirstOpening } = useCoverPreference()
const entry = route.redirectedFrom ?? route
const { data: coverDetail, error: coverError, retry: reloadCover } = useResource(yearbookApi.cover)
function updateCover(cover: Cover) {
  if (coverDetail.value) coverDetail.value = { ...coverDetail.value, cover }
}
const book = ref<InstanceType<typeof BookOpening>>()
const index = usePageIndex()
bindBookPages(() => index.dates.value)
const coverOpen = ref(takeCover(route.fullPath, auth.generation) || (reading.modes.journey && ['/', '/timeline', '/login'].includes(entry.path) &&
  !Object.keys(entry.query).length && !entry.hash && takeFirstOpening()))
const animateJourney = useJourneyMotion(reading)
const skipBookMotion = computed(() => !animateJourney.value)
const arrival = useBookArrival(coverOpen, skipBookMotion)
function openTimeline(skip = false) {
  // 导航栏和账号菜单始终可操作，翻页结束不能把用户从这些位置拉回画布。
  const restoreFocus = page.value?.contains(document.activeElement)
  if (skip) arrival.skip()
  else arrival.finishTurn()
  if (restoreFocus) {
    void nextTick(() => page.value?.querySelector<HTMLElement>('.journey-viewport')?.focus({ preventScroll: true }))
  }
}
function finishArrival() {
  if (arrival.closing.value) return arrival.reset()
  if (coverOpen.value || document.activeElement?.matches('.skip-starlight')) openTimeline(true)
  else arrival.reset()
}
function closeBook() {
  if (arrival.phase.value !== 'live') return
  options.value = false
  camera.cancelCameraInteraction()
  void location.saveCameraLocation(camera.position.value)
  reloadCover()
  arrival.returnToCover()
}
const discovery = ref<'random' | 'today'>()
const bookmarks = useBookmarks()
const foldedDays = computed(() => {
  const types = timeline.types.value?.split(',')
  return new Set(bookmarks.data.value?.filter(row => !timeline.stageId.value && (!types || types.includes(row.type)))
    .map(row => row.date))
})
async function readMemory(date: string) {
  const previousScope = scope.value
  const mode = discovery.value
  await location.saveCameraLocation(camera.position.value)
  if (!mode || discovery.value !== mode || previousScope !== scope.value || !page.value) return
  discovery.value = undefined
  await router.push({ path: '/timeline/day/' + date, query: { ...timeline.filterQuery(), temporary: '1', fromYearbook: route.fullPath } })
}
const width = ref(900), options = ref(false), events = ref(false)
// 只在用户主动选择阶段并合上菜单后展示，拖动年鉴时不推测记录所属阶段。
const pickedStage = ref<LifeStage>()
const stageChapter = ref<LifeStage>()

function selectStage(stage?: LifeStage) {
  pickedStage.value = stage
  timeline.filterStage(stage?.id ?? '')
}

watch([options, journeyReduced, timeline.stageId], ([open, reduced, id], _, onCleanup) => {
  stageChapter.value = undefined
  if (open) return
  const stage = pickedStage.value
  pickedStage.value = undefined
  if (reduced || !stage || stage.id !== id) return
  stageChapter.value = stage
  const timer = setTimeout(() => { stageChapter.value = undefined }, 2800)
  onCleanup(() => clearTimeout(timer))
})

const destinationBusy = ref(false), destinationError = ref('')
let destinationSequence = 0
const scope = computed(() => `${auth.user?.id}.${auth.generation}.${timeline.types.value || 'all'}.${timeline.stageId.value || 'all'}.${store.revision}`)
const range = computed(() => store.range)
const data = useJourneyData(scope, range, timeline)
const settled = ref<CameraPosition>({ center: dayNumber(todayKey()), scale: .65 })
let pushOnSettle = false, loadTimer: ReturnType<typeof setTimeout> | undefined
const camera = useJourneyCamera(width, journeyReduced, range, value => {
  settled.value = value; data.loadVisiblePeriods(value, width.value)
  void location.saveCameraLocation(value, pushOnSettle); pushOnSettle = false
})
const location = useJourneyLocation(width, range, value => {
  // 首次挂载后，历史返回和导航直达仍复用本页，不能让旧扉页或笔迹盖住新位置。
  if (page.value && arrival.phase.value !== 'live') openTimeline(true)
  pushOnSettle = false; camera.restoreCameraPosition(value); settled.value = value; data.loadVisiblePeriods(value, width.value)
})
const selected = ref<Pick<TimeTick, 'day' | 'level'> | null>(null)
const memoryPanel = ref<InstanceType<typeof JourneyMemory>>()
useUnsavedGuard(() => memoryPanel.value?.isEditing ?? false)
async function closeMemory(done: () => void) {
  if (!memoryPanel.value || await memoryPanel.value.confirmDiscard()) done()
}
const chosen = computed(() => selected.value && data.getPeriodPreview(selected.value.day, selected.value.level))
function showPeriodPreview(tick: Pick<TimeTick, 'day' | 'level'>) {
  camera.cancelCameraInteraction()
  selected.value = { day: tick.day, level: tick.level }
}
const currentYear = computed(() => calendar(settled.value.center).year)
const level = computed(() => detailLevel(camera.position.value.scale))
function zoomOutPeriod() {
  const center = camera.position.value.center
  pushOnSettle = true
  camera.animateCameraTo(level.value === 'day' ? insidePeriod(center, 'year', width.value) : { center, scale: .65 })
}
const focusedLabel = computed(() => {
  const at = calendar(settled.value.center)
  if (level.value === 'year') return `${at.year} 年`
  if (level.value === 'month') return `${at.year} 年 ${at.month} 月`
  return `${at.month} 月 ${at.day} 日`
})
const focusedSummaryLabel = computed(() => level.value === 'year' ? '查看年度概览' : level.value === 'month' ? '查看月度概览' : '查看当日记录')
function openFocusedSummary() {
  const center = camera.position.value.center
  if (level.value === 'day') {
    void openDay(dateKey(Math.floor(center)))
    return
  }
  showPeriodPreview({ day: period(center, level.value === 'year' ? 'year' : 'month').start, level: level.value === 'year' ? 'year' : 'month' })
}
const motionHint = ref(false)
let hintTimer: number | undefined
function showMotionHint() {
  if (coverOpen.value || arrival.phase.value !== 'live' || !takeSceneMotionHint()) return
  motionHint.value = true
  hintTimer = window.setTimeout(() => { motionHint.value = false }, 7000)
}
onMounted(showMotionHint)
watch([coverOpen, arrival.phase], ([open]) => {
  if (open) {
    clearTimeout(hintTimer)
    motionHint.value = false
  } else showMotionHint()
})
watch([options, journeyReduced, chosen], () => { motionHint.value = false })
onBeforeUnmount(() => clearTimeout(hintTimer))

const gestureSeen = ref(readGestureSeen())
function readGestureSeen() {
  try { return localStorage.getItem('mylife.gestureSeen') === '1' } catch { return false }
}
function markGestureSeen() {
  if (gestureSeen.value || coverOpen.value) return
  gestureSeen.value = true
  try { localStorage.setItem('mylife.gestureSeen', '1') } catch { /* Hint stays hidden for this session only. */ }
}
watch(camera.position, () => {
  // 持续拖动也要读新视口，合并每帧的位置变化。
  if (loadTimer !== undefined) return
  loadTimer = setTimeout(() => {
    loadTimer = undefined
    const position = camera.position.value
    settled.value = { ...position }
    data.loadVisiblePeriods(position, width.value)
  }, 120)
})
watch(scope, () => {
  if (arrival.phase.value !== 'covered' && arrival.phase.value !== 'live') openTimeline(true)
  selected.value = null
  discovery.value = undefined
  destinationSequence++
  destinationBusy.value = false
  destinationError.value = ''
  events.value = false
  pushOnSettle = false
})
watch(() => auth.generation, () => {
  arrival.skip()
  options.value = false
  discovery.value = undefined
})
watch(options, value => {
  destinationSequence++; destinationBusy.value = false; destinationError.value = ''
  if (value) { camera.cancelCameraInteraction(); settled.value = { ...camera.position.value }; data.loadVisiblePeriods(settled.value, width.value) }
})
async function openDay(date: string, focus?: { type: string; id: string }) {
  const before = scope.value
  camera.cancelCameraInteraction()
  await location.saveCameraLocation(camera.position.value)
  if (!page.value || before !== scope.value) return
  await router.push({ path: '/timeline/day/' + date, query: {
    ...timeline.filterQuery(), fromYearbook: route.fullPath, focusType: focus?.type, focusId: focus?.id,
  } })
}
function enterTimelinePeriod(tick: Pick<TimeTick, 'day' | 'level'>) {
  if (tick.level === 'day') {
    camera.animateCameraTo({ center: tick.day, scale: camera.position.value.scale })
    return
  }
  pushOnSettle = true
  camera.animateCameraTo(insidePeriod(tick.day, tick.level, width.value))
}
async function openPreviewEntry() {
  const entry = chosen.value?.entry
  if (!entry) return
  selected.value = null
  await openDay(entry.date, entry)
}
function openPreviewPeriod() {
  const memory = chosen.value
  if (!memory) return
  selected.value = null
  if (memory.level === 'day') {
    void openDay(dateKey(memory.day))
  } else enterTimelinePeriod(memory)
}
function centerOnDate(date: string) {
  const day = dayNumber(date)
  if (!Number.isFinite(day)) return
  options.value = false; pushOnSettle = true
  store.allowVisit(day)
  camera.animateCameraTo(cameraForDate(day, width.value))
}
function applyRecordTypeFilter(types?: string) {
  void router.replace({ path: route.path, query: { ...route.query, types: types || undefined } })
}
async function navigateToOverviewOrRecent(kind: 'all' | 'recent') {
  const request = ++destinationSequence, requestScope = scope.value
  destinationBusy.value = true; destinationError.value = ''
  try {
    const bounds = await timeline.bounds()
    if (request !== destinationSequence || requestScope !== scope.value || !options.value) return
    if (kind === 'recent') {
      if (!bounds.recentDate) { destinationError.value = '当前筛选下还没有已发生的记录。'; return }
      centerOnDate(bounds.recentDate)
    } else {
      if (!bounds.firstDate || !bounds.lastDate) { destinationError.value = '还没有记录，可以先写下第一篇日记。'; return }
      const first = dayNumber(bounds.firstDate), last = dayNumber(bounds.lastDate)
      if (last - first > 366 * 199) { destinationError.value = '资料跨度超过200年，请用日期定位分段浏览。'; return }
      options.value = false; pushOnSettle = true
      camera.animateCameraTo(overviewCamera(first, last, width.value))
    }
  } catch (cause) {
    if (request === destinationSequence && requestScope === scope.value) destinationError.value = cause instanceof Error ? cause.message : '暂时无法定位记录，请重试。'
  } finally { if (request === destinationSequence) destinationBusy.value = false }
}
onBeforeUnmount(() => { clearTimeout(loadTimer); destinationSequence++; camera.cancelCameraInteraction() })
</script>

<template>
  <div ref="page" class="journey-page yearbook-frame" :data-arrival="arrival.phase.value"
    @pointerdown="markGestureSeen" @wheel.passive="markGestureSeen">
    <MemoryPicker v-if="discovery" :key="discovery" :mode="discovery" @read="readMemory" @close="discovery = undefined" />
    <CurvedJourney :book-title="coverDetail?.cover.title" :print-scenery="animateJourney"
      :arrival="arrival.phase.value" :star-source="arrival.source.value"
      @marked="arrival.dry" @landed="arrival.land" @dried="arrival.seal" @finish="finishArrival"
      :folded-days="foldedDays" :stage-chapter="stageChapter" :camera="camera" :range="range" :position="camera.position.value" :memory="data.getPeriodPreview" @resize="width = $event" @focus="enterTimelinePeriod" @read-day="openDay(dateKey($event))" @inspect="showPeriodPreview">
      <template #book="{ viewport, paperReady }">
        <BookOpening v-if="coverOpen" ref="book" :total="index.dates.value.length"
          :data="coverDetail" :error="coverError" @retry="reloadCover" @saved="updateCover"
          :viewport="viewport" :reduced-motion="skipBookMotion" :paper-ready="paperReady" :closing="arrival.closing.value"
          @mark="arrival.mark" @settle="arrival.reset"
          @print="arrival.print" @opened="openTimeline()" @close="openTimeline(true)" />
      </template>
      <template #tools>
        <div class="journey-actions">
          <template v-if="store.boundsFailed"><span role="status">未能读取长卷范围</span><button @click="store.refreshBounds()">重试</button></template>
          <template v-if="data.errors.value"><span role="status">部分记录未能读取</span><button @click="data.retryFailedPeriods">重试</button></template>
          <ReadingMode label="年鉴" :model-value="reading.modes.journey" @update:model-value="reading.change('journey', $event)" />
          <JourneyOptions :visible="options" :range="range" :types="timeline.types.value" :stage-id="timeline.stageId.value" :current-date="dateKey(camera.position.value.center)"
            :busy="destinationBusy" :error="destinationError" :event-year="data.getPeriodPreview(settled.center,'year').eventCount ? currentYear : undefined"
            @update:visible="options = $event" @filter="applyRecordTypeFilter" @stage="selectStage" @locate="centerOnDate" @overview="navigateToOverviewOrRecent('all')" @recent="navigateToOverviewOrRecent('recent')"
            @events="options = false; events = true">
            <JourneyHelp :camera="camera" />
            <details>
              <summary>长卷风景</summary>
              <TimelineScenePicker />
            </details>
          </JourneyOptions>
          <div v-if="motionHint" class="motion-hint">
            <span role="status">可在「浏览选项」中关闭动态背景</span>
            <button type="button" aria-label="关闭动态背景提示" @click="motionHint = false">×</button>
          </div>
        </div>
      </template>
    </CurvedJourney>
    <footer class="journey-footer" :inert="arrival.phase.value !== 'live' && (arrival.phase.value !== 'covered' || book?.step !== 'closed' || book?.turning)">
      <p class="journey-context" :inert="coverOpen"><strong :key="currentYear" class="focused-period">{{ focusedLabel }}</strong>
        <span v-if="!gestureSeen" class="journey-gesture">拖动穿行 · 滚轮缩放</span>
        <button v-if="level !== 'year'" type="button" class="parent-view" @click="zoomOutPeriod">↑ {{ level === 'day' ? '返回月份' : '返回年份' }}</button>
        <button type="button" class="parent-view" @click="openFocusedSummary">{{ focusedSummaryLabel }}</button>
      </p>
      <div v-if="coverOpen && !animateJourney" class="memory-actions book-tools">
        <span role="status">静态封面</span>
        <button type="button" class="read-preface" @click="book?.advance()">阅读序言 →</button>
      </div>
      <div v-else class="memory-actions book-tools">
        <button :inert="coverOpen" type="button" @click="discovery = 'today'">那年今日</button>
        <button :inert="coverOpen" type="button" class="random-page" @click="discovery = 'random'">
          <svg width="19" height="19" viewBox="0 0 24 24" fill="none" stroke="currentColor"
            stroke-width="1.6" stroke-linejoin="round" aria-hidden="true">
            <path d="M12 6Q7 3 2 5v14q5-2 10 1 5-3 10-1V8M12 6v14M12 6l7-4v13l-7 5" />
          </svg>
          随手翻一页
        </button>
        <button v-if="coverOpen && !arrival.closing.value && !book?.turning" type="button" class="open-book" @click="book?.advance()"><Reading />打开年鉴</button>
        <button v-else-if="animateJourney" type="button" class="close-book" @click="closeBook"><Notebook />合上年鉴</button>
        <button v-else-if="reading.modes.journey" type="button" class="view-cover" @click="closeBook">查看封面</button>
      </div>
    </footer>
    <AppDialog :icon="Reading" v-if="chosen" :visible="true" width="560px" :title="chosen.label" :before-close="closeMemory" @close="selected = null">
      <JourneyMemory ref="memoryPanel" :key="chosen.key" :memory="chosen" @read="openPreviewEntry" @open="openPreviewPeriod" @retry="data.retryFailedPeriods" />
    </AppDialog>
    <JourneyEvents v-if="events" :year="currentYear" :visible="events" @close="events = false" />
  </div>
</template>

<style scoped>
:root:not(.reduce-motion) .focused-period { animation: year-turn .38s ease-out; }
@keyframes year-turn { from { opacity: .36; translate: 0 4px; } }
.memory-actions button {
  display:inline-flex; align-items:center; gap:7px; padding:6px 10px; min-height:40px;
  background:none; color:var(--ink-2); border:0; border-radius:10px; font:var(--type-meta);
}
.memory-actions :is(.close-book,.open-book,.view-cover) { order:3; justify-content:center; min-inline-size:102px; }
.memory-actions :is(.close-book,.open-book) svg { width:18px; height:18px; }
.memory-actions .read-preface { margin-inline-start:10px; color:var(--accent-deep); }
.memory-actions .open-book,.memory-actions button:hover { color:var(--warm); }
.journey-context[inert],.memory-actions [inert] { visibility:hidden; }
.journey-page[data-sealing] :deep(.yearbook-opening), .journey-page[data-sealing] .journey-footer { visibility:hidden; }
.memory-actions { display:flex; align-items:center; margin-inline-start:auto; }

.random-page { order:2; }
.memory-actions button:hover { background:var(--accent-soft); }
@media(max-width:900px) {
  .journey-page .journey-context { flex-basis:100%; gap:4px; }
  .journey-context .parent-view { margin:0; white-space:nowrap; padding-inline:8px; }
  .journey-context .journey-gesture { display:none; }
}
@media(pointer:coarse) { .memory-actions button { min-height:44px; } }
@media(max-width:440px) {
  .memory-actions button,.memory-actions .random-page { gap:4px; padding-inline:6px; font-size:13px; }
}
@media(max-width:352px) {
  .memory-actions button,.memory-actions .random-page { gap:3px; padding-inline:4px; font-size:12px; }
}
/* 隐藏时仍按正常内容占位，标题和页脚的淡入不改变书本或画布的高度。 */
.journey-footer[inert], .journey-page :deep(.journey-intro[inert]) { visibility:hidden; }
.journey-page:is([data-arrival="preparing"],[data-arrival="marking"]) .journey-footer,
.journey-page:is([data-arrival="preparing"],[data-arrival="marking"]) :deep(.journey-intro) {
  visibility:visible;
  animation: retire-tools .18s ease-out both;
}
@keyframes retire-tools { to { opacity:0; } }
.journey-page[data-arrival="awakening"] .journey-footer,
.journey-page[data-arrival="awakening"] :deep(.journey-intro) {
  visibility:visible;
  animation: reveal-tools .55s ease-out 2.13s backwards;
}
@keyframes reveal-tools { from { opacity:0; } }
.journey-footer, .journey-actions { display:flex; align-items:center; gap:12px; flex-wrap:wrap; }
.journey-footer { grid-row:3; justify-content:space-between; padding:10px 2px 16px; color:var(--muted); font-size:12px; }
.parent-view, .memory-actions button {
  min-height:40px; padding:6px 11px; border:0; border-radius:10px; background:none;
  color:var(--ink-2); font:550 14px/1.45 var(--font-sans); white-space:nowrap;
}
.memory-actions svg { width:17px; height:17px; }
.journey-context .parent-view:hover { background:var(--accent-soft); }
.parent-view:hover { background:var(--accent-soft); color:var(--accent-deep); }
.journey-context { flex:1; display:flex; align-items:center; flex-wrap:wrap; gap:9px; margin:0; font-variant-numeric:tabular-nums; }
.journey-context strong { margin-right:auto; color:var(--ink-2); font:550 13px/1.5 var(--font-sans); }
.journey-gesture { padding-inline-start:9px; border-inline-start:1px solid var(--line); letter-spacing:.04em; }
.journey-actions { position: relative; }
.motion-hint {
  position: absolute;
  z-index: 5;
  inset: calc(100% + 10px) 0 auto auto;
  display: flex;
  align-items: center;
  width: max-content;
  max-width: calc(100vw - 64px);
  padding-left: 14px;
  border-radius: 14px;
  border: 1px solid var(--line);
  background: var(--surface);
  box-shadow: var(--shadow-pop);
  color: var(--ink-2);
  font: 500 13px/1.6 var(--font-sans);
  pointer-events: none;
}
.motion-hint button {
  pointer-events: auto;
  min-width: 44px;
  min-height: 44px;
  border: 0;
  background: none;
  font-size: 20px;
  color: var(--muted);
}
.motion-hint button:hover { color: var(--ink); }
.journey-actions :deep(.popover-trigger) { min-height:40px; padding:7px 12px; border:1px solid var(--line); border-radius:999px; color:var(--ink-2); background:var(--surface); font:550 12px/1.4 var(--font-sans); }
.journey-actions :deep(.popover-trigger:hover) { color:var(--accent-deep); background:var(--accent-soft); }
@media (max-width:600px) { .journey-footer,.journey-actions { gap:5px; } .journey-gesture { display:none; } .journey-footer { padding-bottom:14px; } }
@media (max-width:420px) {
  .journey-actions:not(:has([role="status"])) { flex-wrap:nowrap; flex-shrink:0; }
  .journey-actions :deep(.popover-trigger) { padding-inline:8px; }
}
@media (max-height:615px) {
  .journey-footer { padding-block:10px 14px; }
  .journey-gesture { display:none; }
}
</style>
