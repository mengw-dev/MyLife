<script setup lang="ts">
import { computed, onBeforeUnmount, onMounted, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { useAuthStore } from '@/stores/auth'
import { todayKey } from '@/shared/utils/date'
import CurvedJourney from '../components/CurvedJourney.vue'
import JourneyMemory from '../components/JourneyMemory.vue'
import JourneyOptions from '../components/JourneyOptions.vue'
import JourneyEvents from '../components/JourneyEvents.vue'
import JourneyHelp from '../components/JourneyHelp.vue'
import { useJourneyCamera } from '../composables/useJourneyCamera'
import { useJourneyData } from '../composables/useJourneyData'
import { useJourneyLocation } from '../composables/useJourneyLocation'
import { journeyReduced } from '../composables/useJourneyPreferences'
import { useTimeline } from '../composables/useTimeline'
import { useTimelineStore } from '../stores/timeline'
import { calendar, dateKey, dayNumber, detailLevel, period, viewportCaption, type CameraPosition, type TimeTick } from '../utils/journeyTime'

const router = useRouter(), route = useRoute(), auth = useAuthStore(), store = useTimelineStore(), timeline = useTimeline()
const width = ref(900), options = ref(false), events = ref(false), hint = ref(true)
const destinationBusy = ref(false), destinationError = ref('')
let destinationSequence = 0
const scope = computed(() => `${timeline.demo.value ? 'demo' : auth.user?.id}.${auth.generation}.${timeline.types.value || 'all'}.${store.revision}`)
const data = useJourneyData(scope)
const settled = ref<CameraPosition>({ center: dayNumber(todayKey()), scale: .65 })
let pushOnSettle = false, loadTimer: ReturnType<typeof setTimeout> | undefined
const camera = useJourneyCamera(width, journeyReduced, value => {
  settled.value = value; data.loadView(value, width.value)
  void location.save(value, pushOnSettle); pushOnSettle = false
})
const location = useJourneyLocation(width, value => {
  pushOnSettle = false; camera.restore(value); settled.value = value; data.loadView(value, width.value)
})
const chosen = computed(() => data.memory(settled.value.center, detailLevel(settled.value.scale)))
const currentYear = computed(() => calendar(settled.value.center).year)
const context = computed(() => viewportCaption(camera.position.value, width.value))
watch(camera.position, value => {
  clearTimeout(loadTimer)
  loadTimer = setTimeout(() => { settled.value = { ...value }; data.loadView(value, width.value) }, 180)
})
watch(scope, () => { destinationSequence++; destinationBusy.value = false; destinationError.value = ''; events.value = false; pushOnSettle = false })
watch(() => auth.generation, () => { options.value = false })
watch(options, value => {
  destinationSequence++; destinationBusy.value = false; destinationError.value = ''
  if (value) { camera.cancel(); settled.value = { ...camera.position.value }; data.loadView(settled.value, width.value) }
})
function focus(tick: Pick<TimeTick, 'day' | 'level'>) {
  pushOnSettle = true
  if (tick.level === 'day') { camera.fly({ center: tick.day, scale: camera.position.value.scale }); return }
  const p = period(tick.day, tick.level)
  camera.fly({ center: (p.start + p.end) / 2, scale: tick.level === 'year' ? width.value / 420 : Math.min(80, width.value / 9) })
}
function open() {
  if (chosen.value.level === 'day') {
    void location.save(camera.position.value).then(() => router.push(timeline.dayLink(dateKey(chosen.value.day))))
  } else focus(chosen.value)
}
function locate(date: string) {
  const day = dayNumber(date)
  if (!Number.isFinite(day)) return
  options.value = false; pushOnSettle = true
  camera.fly({ center: day, scale: Math.min(80, width.value / 9) })
}
function filter(types?: string) {
  void router.replace({ path: route.path, query: { ...route.query, types: types || undefined } })
}
async function destination(kind: 'all' | 'recent') {
  const request = ++destinationSequence, requestScope = scope.value
  destinationBusy.value = true; destinationError.value = ''
  try {
    const bounds = await timeline.bounds()
    if (request !== destinationSequence || requestScope !== scope.value || !options.value) return
    if (kind === 'recent') {
      if (!bounds.recentDate) { destinationError.value = '当前筛选下还没有已发生的记录。'; return }
      locate(bounds.recentDate)
    } else {
      if (!bounds.firstDate || !bounds.lastDate) { destinationError.value = '还没有记录，可以先写下第一篇日记。'; return }
      const first = dayNumber(bounds.firstDate), last = dayNumber(bounds.lastDate)
      if (last - first > 366 * 199) { destinationError.value = '资料跨度超过200年，请用日期定位分段浏览。'; return }
      options.value = false; pushOnSettle = true
      camera.fly({ center:(first+last)/2, scale:width.value/Math.max(420,(last-first+1)*1.18) })
    }
  } catch (cause) {
    if (request === destinationSequence && requestScope === scope.value) destinationError.value = cause instanceof Error ? cause.message : '暂时无法定位记录，请重试。'
  } finally { if (request === destinationSequence) destinationBusy.value = false }
}
function hideHint() { hint.value = false; try { sessionStorage.setItem('mylife.journey.hint', 'seen') } catch { /* Optional hint. */ } }
onMounted(() => {
  try { hint.value = sessionStorage.getItem('mylife.journey.hint') !== 'seen' } catch { /* Show help. */ }
})
onBeforeUnmount(() => { clearTimeout(loadTimer); destinationSequence++ })
</script>

<template>
  <div class="journey-page">
    <header class="journey-toolbar"><div><p class="folio-kicker">{{ timeline.demo.value ? '虚构示例 · 只读年鉴' : 'MYLIFE / 我的私人年鉴' }}</p><p class="journey-context">{{ context }}</p></div>
      <div class="journey-actions"><button class="text-button" @click="camera.cancel(); events = true">年度事件</button><JourneyOptions :visible="options" :types="timeline.types.value" :current-date="dateKey(camera.position.value.center)" :busy="destinationBusy" :error="destinationError" @update:visible="options = $event" @filter="filter" @locate="locate" @overview="destination('all')" @recent="destination('recent')" /></div>
    </header>
    <CurvedJourney :camera="camera" :memory="data.memory" @resize="width = $event" @focus="focus" />
    <div class="journey-notice"><template v-if="data.errors.value"><span role="status">部分回忆未能读取</span><button class="text-button" @click="data.retry">重试</button></template><template v-else-if="hint"><span>滚轮走近时光 · 拖动前后浏览</span><button class="text-button" aria-label="收起操作提示" @click="hideHint">知道了</button></template><span v-else>{{ timeline.demo.value ? '人物与经历均为虚构，图片为示意插画' : '曲线只作路径，不代表心情或人生评分' }}</span><JourneyHelp :camera="camera" /></div>
    <JourneyMemory :memory="chosen" @open="open" @retry="data.retry" />
    <JourneyEvents v-if="events" :year="currentYear" :visible="events" @close="events = false" />
  </div>
</template>

<style scoped>
.journey-page { width:100%; max-width:1480px; margin:0 auto; padding:18px clamp(16px,4vw,64px) 6px; flex:1; display:grid; grid-template-rows:auto minmax(300px,1fr) auto auto; min-width:0; }
.journey-toolbar { display:flex; justify-content:space-between; align-items:center; gap:12px; padding:8px 4px 0; }.journey-context { font:400 22px/1.5 var(--font-serif); margin-top:5px; }.journey-actions { display:flex; align-items:center; gap:12px; }
.text-button { border:0; background:none; color:var(--accent-deep); min-height:36px; padding:6px; font-size:12px; }.journey-notice { display:flex; justify-content:center; align-items:center; gap:12px; min-height:34px; font-size:11px; color:var(--muted); }
@media(max-width:600px) { .journey-page { padding-top:8px; }.journey-context { font-size:19px; }.journey-actions { gap:4px; }.folio-kicker { font-size:9px; } }
</style>
