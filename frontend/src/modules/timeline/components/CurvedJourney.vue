<script setup lang="ts">
import { journeyReduced, sceneMotionActive, showWeatherMotion, showPreviewWeather, timelineScene } from '../composables/useJourneyPreferences'
import type { BookArrival } from '../composables/useBookArrival'
import { computed, onBeforeUnmount, onMounted, ref, watch } from 'vue'
import { useJourneyEffects } from '../composables/useJourneyEffects'
import { ENTRY_LABELS } from '../types/timeline'
import AppImage from '@/shared/components/AppImage.vue'
import { weatherLabels } from '@/shared/types/weather'
import WeatherLabel from '@/shared/components/WeatherLabel.vue'
import PhotoWeather from './PhotoWeather.vue'
import { layoutDayPhotos } from '../utils/dayPhotos'
import { bookInMotion } from '@/modules/yearbook/turnState'
import JourneyStar from './opening/JourneyStar.vue'
import SceneryAwakening from './opening/SceneryAwakening.vue'
import { usePaperScenery } from './opening/usePaperScenery'
import { dryField, raySpeed, wakeField, type Point } from './opening/starlightTiming'
import { starShape, type StarSource } from '@/modules/yearbook/components/opening/yearbookStar'
import JourneyPageLight from './JourneyPageLight.vue'
import JourneyScenery from './JourneyScenery.vue'
import type { useJourneyCamera } from '../composables/useJourneyCamera'
import type { LifeStage } from '@/shared/types/entities'
import type { JourneyMemory } from '../types/journey'
import { calendar, detailLevel, layoutLabels, levelBounds, pathY, period, screenX, smooth, timeAt, visibleTicks, type TimeTick, type CameraPosition, type JourneyRange } from '../utils/journeyTime'
import { neighboringPeriods } from '../utils/preview'

const props = defineProps<{
  camera?: ReturnType<typeof useJourneyCamera>
  range?: JourneyRange
  position: CameraPosition
  foldedDays?: Set<string>
  bookTitle?: string
  stageChapter?: LifeStage
  previewLevel?: TimeTick['level']
  arrival?: BookArrival
  printScenery?: boolean
  starSource?: StarSource
  memory: (day: number, level: TimeTick['level']) => JourneyMemory
}>()
const emit = defineEmits<{ marked: []; dried: []; landed: []; finish: []; resize: [width: number]; focus: [tick: TimeTick]; readDay: [day: number]; inspect: [tick: Pick<TimeTick, 'day' | 'level'>] }>()
const viewport = ref<HTMLElement>(), width = ref(900), height = ref(400)
const metricsRevision = ref(0)
const { opening, shift, resting, skipOpening } = useJourneyEffects(() => props.position, !!props.previewLevel)
// 月份图文排在曲线下方，年份在上方。让预览中心按图文方向留出空间。
const verticalOffset = computed(() => {
  const { center, scale } = props.position
  if (props.previewLevel === 'month' || props.previewLevel === 'year') {
    const anchor = props.previewLevel === 'month' ? .28 : .72
    return height.value * anchor - pathY(center, scale, height.value)
  }
  return Math.min(height.value * .1, 76) * (1 - smooth(1, 5, scale))
})
function routeY(day: number) {
  return pathY(day, props.position.scale, height.value) + verticalOffset.value
}
let fontFamily = 'Georgia, "Times New Roman", serif'
const context = document.createElement('canvas').getContext('2d')
const labelWidths = new Map<string, number>()
function measureViewport(text: string, size: number) {
  const key = `${size}:${text}`
  const cached = labelWidths.get(key)
  if (cached !== undefined) return cached
  // 不支持 2D 画布时，按半角数字与全角汉字估算占位，刻度仍然可用。
  let measured = 2
  if (context) {
    context.font = `${size}px ${fontFamily}`
    measured += context.measureText(text).width
  } else {
    for (const char of text) measured += size * (char === ' ' ? .35 : /[0-9]/.test(char) ? .65 : 1)
  }
  if (labelWidths.size >= 512) labelWidths.clear()
  labelWidths.set(key, measured)
  return measured
}
const activeLevel = computed(() => props.previewLevel ?? detailLevel(props.position.scale))
const ticks = computed(() => {
  const level = activeLevel.value
  const position = props.position
  const visible = props.previewLevel
    ? neighboringPeriods(position.center, level).map(({ key, start }): TimeTick => {
        const date = calendar(start)
        const label = level === 'year' ? `${date.year} 年` : level === 'month' ? `${date.month} 月` : `${date.day} 日`
        return { key, day: start, level, label, opacity: 1, labelOpacity: 1, priority: 1 }
      })
    : visibleTicks(position, width.value, props.range)
  return visible.map(tick => {
    const memory = props.memory(tick.day, tick.level)
    const meaningfulYear = tick.level === 'year' && memory.status === 'ready' && memory.source !== 'empty'
    const recordedDay = tick.level === 'day' && memory.count > 0
    const parentLabel = (level === 'day' && tick.level !== 'day') || (level === 'month' && tick.level === 'year')
    const focused = tick.key === selectedKey.value
    const emptyYear = tick.level === 'year' && !meaningfulYear && !focused
    const labelOpacity = focused || meaningfulYear || recordedDay ? tick.opacity : tick.labelOpacity
    return {
      ...tick,
      nodeInset: props.previewLevel || tick.level === 'day' ? 16 : tick.level === 'year' ? 25 : 70,
      labelOpacity: parentLabel ? 0 : labelOpacity,
      opacity: parentLabel ? 0 : emptyYear ? tick.labelOpacity : tick.opacity,
      priority: focused ? 110 : meaningfulYear || recordedDay ? 100 : tick.priority,
      x: screenX(tick.day, position, width.value),
      y: routeY(tick.day),
      memory,
    }
  })
})
const chapter = computed(() => {
  const stage = props.stageChapter
  if (stage) return {
    eyebrow: `${stage.startDate.replaceAll('-', '.')} — ${stage.endDate?.replaceAll('-', '.') ?? '至今'}`,
    title: stage.name,
  }
  const date = calendar(props.position.center)
  if (activeLevel.value === 'year') return {
    eyebrow: '我的年鉴',
    title: props.bookTitle || '岁月有迹',
    description: '把平凡的日子，走成自己的年鉴。',
  }
  if (activeLevel.value === 'month') return {
    eyebrow: `${date.year} 年`,
    title: '这一年的片段',
    description: '靠近时间，看看这一年里发生过什么。',
  }
  return {
    eyebrow: `${date.year} 年 ${date.month} 月`,
    title: '日常的微光',
    description: '每一天，都值得被认真看见。',
  }
})
const covered = computed(() => props.arrival === 'covered')
const marking = computed(() => props.arrival === 'marking')
const drying = computed(() => props.arrival === 'drying')
const closing = computed(() => props.arrival === 'preparing' || marking.value || drying.value)
const blocked = computed(() => covered.value || props.arrival === 'printed' || closing.value)
const live = computed(() => !props.arrival || props.arrival === 'live')
const printed = computed(() => props.arrival === 'printed' || props.arrival === 'flight')
const awakening = computed(() => props.arrival === 'awakening')
const travelling = computed(() => props.arrival === 'printed' || props.arrival === 'flight')
const paperSize = computed(() => ({ width: width.value, height: height.value }))
const makePaper = computed(() => !!props.printScenery && (covered.value || props.arrival === 'preparing'))
const paper = usePaperScenery(viewport, makePaper, width, height)
const paperStyle = computed(() => paper.value ? { '--paper-impression': `url(${paper.value.url})` } : undefined)
const starTarget = ref<Point>()
const paperDelay = computed(() => {
  const field = drying.value ? dryField : wakeField
  return field(paperSize.value, starTarget.value!, lineAt)
})
function lineAt(x: number) {
  return routeY(timeAt(x, props.position, width.value))
}
watch(blocked, value => {
  if (value) skipOpening()
}, { immediate: true })
// 测量当前真实高亮节点。若节点已随外部导航移走，则不另造一个落点。
watch([() => props.starSource, marking], ([source, placing]) => {
  if (!placing && drying.value) return
  starTarget.value = undefined
  if (!source && !placing) return
  const element = viewport.value
  const dot = element?.querySelector('.journey-node.selected .node-dot')
  if (!element) return emit('finish')
  if (!dot) {
    if (marking.value) {
      // 小屏上月初或年初可能不在视野内，沿当前日期在曲线上的投影收起这一页。
      const center = screenX(props.position.center, props.position, width.value)
      starTarget.value = { x: center, y: lineAt(center) }
      return
    }
    // 开卷时仍以实际刻度为终点，屏外部分由画布裁切。
    const day = period(props.position.center, activeLevel.value).start
    const x = screenX(day, props.position, width.value)
    if (x >= 0 && x <= width.value) return emit('finish')
    starTarget.value = { x, y: routeY(day) }
    return
  }
  const box = dot.getBoundingClientRect()
  const frame = element.getBoundingClientRect()
  starTarget.value = {
    x: box.left + box.width / 2 - frame.left - element.clientLeft,
    y: box.top + box.height / 2 - frame.top - element.clientTop,
  }
}, { flush: 'post' })
watch([width, height, timelineScene], () => { if (travelling.value || awakening.value || closing.value) emit('finish') })
watch(live, value => { if (value) paper.value = undefined })
function takeControl() {
  skipOpening()
  if (travelling.value || awakening.value) emit('finish')
}
function nodeLight(x: number) {
  return starTarget.value ? Math.abs(x - starTarget.value.x) / raySpeed + 'ms' : undefined
}
const showSceneMotion = computed(() => (live.value || props.arrival === 'preparing' || marking.value || drying.value)
  && !bookInMotion.value && !props.previewLevel && sceneMotionActive.value
  && (activeLevel.value !== 'day' || ['lake', 'steps', 'rain', 'snow'].includes(timelineScene.value)))
const selectedKey = computed(() => period(props.position.center, activeLevel.value).key)
const yearPreview = computed(() => {
  if (props.previewLevel || activeLevel.value !== 'year' || props.position.scale > 1.5
    || props.camera?.dragging.value || height.value < 400) return
  const memory = ticks.value.find(tick => tick.key === selectedKey.value)?.memory
  if (memory?.status === 'ready' && memory.source !== 'empty') return memory
})
const visible = ref(true)
const foreground = ref(!document.hidden)
const syncForeground = () => { foreground.value = !document.hidden }
const photoMotion = computed(() => live.value && visible.value && foreground.value && !bookInMotion.value
  && !journeyReduced.value && (props.previewLevel ? showPreviewWeather.value : showWeatherMotion.value))
const bounds = computed(() => props.range && levelBounds(props.range, activeLevel.value))
// 图片失败只撤掉这一张。离开可见区、换筛选或记录更新后允许重新读取。
const missingPhotos = ref(new Map<string, string>())
watch(ticks, current => {
  if (!missingPhotos.value.size) return
  for (const [key, src] of missingPhotos.value) {
    if (!current.some(tick => tick.key === key && tick.memory.cover === src)) missingPhotos.value.delete(key)
  }
})
function hideFailedPhoto(key: string, src: string | null) {
  if (src) missingPhotos.value.set(key, src)
}

// 镜头停在两天之间时，平滑收回到对应日期，而不是在惯性结束时突然换图。
const focusOffset = ref(0)
watch(() => props.camera?.moving.value, (moving, previous, onCleanup) => {
  focusOffset.value = 0
  if (moving || !previous || journeyReduced.value || activeLevel.value !== 'day') return
  const offset = props.position.center - Math.floor(props.position.center)
  if (offset < .001) return
  const start = performance.now()
  let frame = 0
  function settle(now: number) {
    const progress = Math.min(1, Math.max(0, (now - start) / 180))
    focusOffset.value = offset * (1 - progress) ** 2
    if (progress < 1) frame = requestAnimationFrame(settle)
  }
  settle(start)
  onCleanup(() => cancelAnimationFrame(frame))
})
const dayPhotos = computed(() => {
  if (activeLevel.value !== 'day') return []
  const images = ticks.value.filter(tick => tick.level === 'day' && tick.memory.status === 'ready' && tick.memory.cover
    && missingPhotos.value.get(tick.key) !== tick.memory.cover)
  const center = props.position.center
  return layoutDayPhotos(images, width.value, props.camera?.moving.value ? center : Math.floor(center) + focusOffset.value)
})

const labels = computed(() => {
  void metricsRevision.value
  // layoutLabels 已按中心坐标排除越界标签，这里不再二次夹住，避免与 translate(-50%) 语义冲突。
  const laid = layoutLabels(ticks.value, props.position, width.value, height.value, measureViewport, verticalOffset.value)
  // 同带重叠的次要标签让位，避免日标签与注记文字互相压字
  const kept: { x: number; y: number; w: number; h: number }[] = []
  const dropped = new Set<string>()
  for (const label of [...laid].sort((a, b) => b.priority - a.priority)) {
    const rect = { x: label.x, y: label.y, w: label.width, h: label.fontSize * 1.3 }
    const hit = kept.some(k => Math.abs(k.y - rect.y) < (k.h + rect.h) / 2
      && Math.abs(k.x - rect.x) < (k.w + rect.w) / 2)
    if (hit) dropped.add(label.level + label.key)
    else kept.push(rect)
  }
  return laid.map(label => dropped.has(label.level + label.key) ? { ...label, labelOpacity: 0 } : label)
})
// Label each visible run once. Drilling, panning and direct links share the same calendar context.
const headings = computed(() => {
  const level = activeLevel.value
  if (level === 'year' || props.previewLevel) return []
  const parent = level === 'day' ? 'month' : 'year'
  const camera = props.position
  const first = period(Math.max(timeAt(0, camera, width.value), bounds.value?.start ?? -Infinity), parent)
  const right = Math.min(timeAt(width.value, camera, width.value), bounds.value?.end ?? Infinity)
  const groups: { day: number; level: typeof parent; text: string; fullLabel: string; left: number; boundary: number; top: number }[] = []
  let range = first
  while (range.start <= right) {
    const date = calendar(range.start)
    const showYear = range.start === first.start || date.month === 1
    const fullLabel = parent === 'year' ? `${date.year} 年` : `${date.year} 年 ${date.month} 月`
    const text = parent === 'month' && !showYear ? `${date.month} 月` : fullLabel
    const boundary = screenX(range.start, camera, width.value)
    const left = Math.max(8, Math.min(boundary, width.value - measureViewport(text, 15) - 8))
    const y = routeY(timeAt(left, camera, width.value))
    const previous = groups.at(-1)
    const stagger = previous && left < previous.left + measureViewport(previous.text, 15) + 12 ? 26 : 0
    // 月级和日级刻度交叠的缩放区间，年份移到日期行上方。
    const rightEdge = left + measureViewport(text, 15) + 6
    let top = level === 'day' ? height.value - 46 : y - 62
    if (level === 'month') {
      for (const label of labels.value) {
        if (label.level !== 'day' || label.labelOpacity < .01) continue
        if (label.x + label.width / 2 >= left - 6 && label.x - label.width / 2 <= rightEdge) {
          top = Math.min(top, label.y - 49)
        }
      }
    }
    groups.push({ day:range.start, level:parent, text, fullLabel, left, boundary, top:Math.max(4, top - stagger) })
    const next = period(range.end, parent)
    if (next.start <= range.start) break
    range = next
  }
  return groups
})
const hittable = computed(() => new Set(labels.value.filter(t => t.labelOpacity > .2).map(t => t.level + t.key)))
const memories = computed(() => {
  const byKey = new Map(ticks.value.map(t => [t.key, t.memory]))
  const scale = props.position.scale
  const recorded = labels.value.filter(label => label.level === 'day' && byKey.get(label.key)?.count)
    .sort((a, b) => a.x - b.x)
  const daySpacing = new Map(recorded.map((label, i) => [
    label.key, Math.min(label.x - (recorded[i - 1]?.x ?? -Infinity), (recorded[i + 1]?.x ?? Infinity) - label.x),
  ]))
  return labels.value.flatMap(label => {
    const memory = byKey.get(label.key)
    if (!memory || memory.status !== 'ready' || memory.source === 'empty') return []
    if (label.level === 'month' && memory.source !== 'profile' && !memory.cover) return []
    const days = label.level === 'year' ? 365 : label.level === 'month' ? 28 : 1
    const spacing = days * scale
    const alpha = label.level === 'day' ? label.labelOpacity : label.labelOpacity * smooth(42, 68, spacing)
    if (alpha < .35) return []
    const available = daySpacing.get(label.key) ?? spacing
    const gap = label.level === 'day' ? 6 : 14
    const column = Math.min(label.level === 'day' ? 176 : 152, available - gap, 2 * Math.min(label.x, width.value - label.x) - 6)
    if (column < (label.level === 'day' ? 24 : 44)) return []
    const below = label.level === 'month'
    const edge = label.y + (below ? 1 : -1) * (label.height / 2 + 5)
    const room = below ? height.value - edge : edge
    const photoSpace = label.level === 'year' ? smooth(54, 82, column) : smooth(70, 120, column)
    const photoAlpha = photoSpace * smooth(82, 116, room)
    if (label.level === 'month' && memory.source !== 'profile' && photoAlpha <= .01) return []
    return [{ label, memory, alpha, column, edge, below, photoAlpha }]
  })
})
const route = computed(() => {
  const camera = props.position
  const start = bounds.value ? Math.max(-24, screenX(bounds.value.start, camera, width.value)) : -24
  const end = bounds.value
    ? Math.min(width.value + 24, screenX(bounds.value.end, camera, width.value))
    : width.value + 24
  const point = (x: number) => `${x},${routeY(timeAt(x, camera, width.value)).toFixed(2)}`
  let d = 'M' + point(start)
  for (let x = start + 12; x < end; x += 12) d += ' L' + point(x)
  return { path: d + ' L' + point(end), start, length: Math.max(1, end - start) }
})
function entryDelay(x: number) {
  return opening.value ? ((x - route.value.start) / route.value.length) + 's' : undefined
}
function handleTickClick(tick: TimeTick, e: MouseEvent) {
  if (props.camera?.shouldSuppressClick(e)) return
  viewport.value?.focus({ preventScroll: true })
  emit('focus', tick)
}
// 星点、照片只是移动镜头；日期与标题是明确的阅读入口，包括没有记录的日子。
function handleDateClick(tick: TimeTick, event: MouseEvent) {
  if (tick.level !== 'day') {
    handleTickClick(tick, event)
    return
  }
  if (!props.previewLevel && !props.camera?.shouldSuppressClick(event)) emit('readDay', tick.day)
}
function handleMemoryClick(tick: TimeTick, event: MouseEvent) {
  if (tick.level !== 'month') {
    handleTickClick(tick, event)
    return
  }
  if (!props.camera?.shouldSuppressClick(event)) emit('inspect', tick)
}
function handleTimelineKeydown(e: KeyboardEvent) {
  if (!props.camera || e.defaultPrevented || e.ctrlKey || e.metaKey || e.altKey
    || (e.target as Element).closest('input,textarea,select')) return
  if (!['ArrowLeft', 'ArrowRight', '+', '=', '-', 'Escape'].includes(e.key)) return
  e.preventDefault()
  if (e.key === 'ArrowLeft' || e.key === 'ArrowRight') props.camera.panByPixels(width.value * (e.key === 'ArrowLeft' ? -.45 : .45))
  else if (e.key === 'Escape') props.camera.cancelCameraInteraction()
  else props.camera.zoomByFactor(e.key === '-' ? 1 / 1.8 : 1.8)
}
function handleWheel(event: WheelEvent) {
  if (blocked.value) return
  takeControl()
  props.camera?.handleWheel(event)
}
let observer: ResizeObserver | undefined
let visibility: IntersectionObserver | undefined
onMounted(() => {
  const element = viewport.value!
  fontFamily = getComputedStyle(element).getPropertyValue('--font-numeral') || fontFamily
  labelWidths.clear()
  void document.fonts?.ready.then(() => {
    labelWidths.clear()
    metricsRevision.value++
  })
  if (props.camera) element.addEventListener('wheel', handleWheel, { passive: false })
  observer = new ResizeObserver(([entry]) => {
    width.value = entry.contentRect.width; height.value = entry.contentRect.height; emit('resize', width.value)
  })
  observer.observe(element)
  document.addEventListener('visibilitychange', syncForeground)
  if (typeof IntersectionObserver !== 'undefined') {
    visibility = new IntersectionObserver(([entry]) => { visible.value = entry.isIntersecting })
    visibility.observe(element)
  }
})
onBeforeUnmount(() => {
  observer?.disconnect()
  visibility?.disconnect()
  document.removeEventListener('visibilitychange', syncForeground)
  viewport.value?.removeEventListener('wheel', handleWheel)
})
</script>

<template>
  <div class="journey-shell" :class="{ 'book-layout': !previewLevel }">
    <header v-if="!previewLevel" class="journey-intro" :inert="!live">
      <div :key="stageChapter?.id" class="chapter-title">
        <span>{{ chapter.eyebrow }}</span>
        <h1>{{ chapter.title }}</h1>
      </div>
      <slot name="tools" />
    </header>
    <div class="journey-stage" :class="{ preview: !!previewLevel }" :style="paperStyle">
    <section ref="viewport" class="journey-viewport" :class="{ opening, resting: resting && live, covered, printed, awakening, marking, drying,
      single: width / height < 1.3, dragging: camera?.dragging.value, miniature: !!previewLevel }" :inert="!!previewLevel || blocked" :tabindex="previewLevel || blocked ? -1 : 0"
    aria-label="岁月长卷，滚轮缩放，左右拖动浏览；可在操作帮助使用辅助导航"
    :data-scale="position.scale" :data-center="position.center" :data-level="activeLevel"
    @keydown.capture="takeControl" @pointerdown.capture="takeControl"
    @pointerdown="camera?.handlePointerDown($event)" @pointermove="camera?.handlePointerMove($event)" @pointerup="camera?.handlePointerEnd($event)" @pointercancel="camera?.handlePointerEnd($event)" @lostpointercapture="camera?.handlePointerEnd($event)" @keydown="handleTimelineKeydown">

    <slot name="scenery">
      <JourneyScenery :month="calendar(position.center).month" :scene="timelineScene" :level="activeLevel" :animated="showSceneMotion"
        :position="showSceneMotion && timelineScene === 'steps' ? position : undefined"
        :style="showSceneMotion ? { '--pan': shift + 'px' } : undefined" />
    </slot>
    <SceneryAwakening v-if="(awakening || drying) && starTarget && viewport" :drying="drying"
      :paper="paper" :sheet="paperSize" :viewport="viewport" :arrival="paperDelay" @finish="drying ? emit('dried') : emit('finish')" />
    <svg class="journey-route" aria-hidden="true"><path :d="route.path" class="route-glow" pathLength="1" />
      <path class="route-line" :d="route.path" pathLength="1" />
      <JourneyPageLight v-if="awakening && starTarget" :path="route.path" :origin="starTarget"
        :start="route.start" :end="route.start + route.length" :route-y="lineAt" />
      <g v-if="showSceneMotion && timelineScene === 'ribbon'" class="route-light">
        <path :d="route.path" class="light-halo" pathLength="1" />
        <path :d="route.path" class="light-core" pathLength="1" />
      </g>
      <line v-for="group in headings" :key="group.day" :x1="group.boundary" :x2="group.boundary"
        :y1="routeY(group.day)-5" :y2="routeY(group.day)+10" stroke="var(--line-strong)" /></svg>
    <button v-for="group in headings" :key="group.day" type="button" class="period-heading"
      :style="{left:group.left+'px', top:group.top+'px'}"
      :aria-label="'查看' + group.fullLabel + '概览'" @click="!camera?.shouldSuppressClick($event) && $emit('inspect', group)">
      <span>{{ group.text }}</span>
    </button>
    <template v-for="tick in ticks" :key="tick.level + tick.key">
      <button v-if="tick.opacity > .01 && tick.x >= tick.nodeInset && tick.x <= width - tick.nodeInset" class="journey-node"
        :class="[tick.level, { recorded: tick.memory.count > 0 || tick.memory.source === 'profile', milestone: tick.level !== 'year' && tick.memory.eventCount > 0, selected: tick.key === selectedKey }]"
        :style="{ left: tick.x + 'px', top: tick.y + 'px', opacity: tick.opacity, '--arrival': entryDelay(tick.x), '--ray-at': nodeLight(tick.x) }"
        :disabled="tick.level !== activeLevel || !hittable.has(tick.level + tick.key)" :tabindex="tick.level === activeLevel && hittable.has(tick.level + tick.key) ? 0 : -1"
        :aria-pressed="tick.key === selectedKey"
        :aria-label="`${tick.memory.label}，${foldedDays?.has(tick.key) ? '有折页，' : ''}${tick.memory.title}，${tick.level === 'day' ? tick.memory.kinds.map(k => ENTRY_LABELS[k.type] + k.count + '条').join('，') : ''}，${tick.level === 'day' ? '选择这一天' : '走近这段时间'}`"
        :data-time="tick.key" @click="handleTickClick(tick, $event)">
        <span v-if="tick.level === 'day' && tick.memory.kinds.length" class="kind-marks">
          <span v-if="foldedDays?.has(tick.key)" class="fold-mark" title="有折页" />
          <i v-for="kind in tick.memory.kinds" :key="kind.type" :class="kind.type" />
        </span>
        <span class="node-dot">
          <svg v-if="tick.key === selectedKey" class="node-star" viewBox="-13 -13 26 26" aria-hidden="true">
            <path :d="starShape" />
          </svg>
        </span>
      </button>
    </template>
    <button v-for="label in labels" :key="label.level + label.key" type="button" class="journey-label" :class="{ current: label.key === selectedKey }"
      :disabled="label.level !== activeLevel || label.labelOpacity < .2" :tabindex="label.level === 'day' && !previewLevel ? 0 : -1"
      :aria-label="label.level === 'day' && !previewLevel ? '查看 ' + label.key + ' 的当日记录' : undefined"
      :data-label-time="label.key" :data-label-level="label.level" @click="handleDateClick(label, $event)"
      :style="{ left:label.x+'px', top:label.y+'px', width:label.width+'px', fontSize:label.fontSize+'px', opacity:label.labelOpacity }">{{ label.label }}</button>
    <button v-for="{ point, edge, width: photoWidth, focus } in dayPhotos" :key="'photo:' + point.key"
      type="button" class="node-memory day-photo" :data-photo-date="point.key"
      @error.capture="hideFailedPhoto(point.key, point.memory.cover)"
      :aria-label="[point.memory.label, point.memory.title, point.memory.weatherCode && weatherLabels[point.memory.weatherCode], '选择这一天'].filter(Boolean).join('，')"
      :style="{ left: point.x+'px', top: edge+'px', width: photoWidth+'px', opacity: point.opacity }"
      @click="handleTickClick(point, $event)">
      <span class="node-cover" :style="{ '--arrival': entryDelay(point.x), '--focus': focus }">
        <AppImage :key="point.memory.cover ?? ''" :src="point.memory.cover" alt="" ratio="3 / 2" />
        <PhotoWeather v-if="photoMotion && point.memory.weatherCode" :day="point.day"
          :class="{ 'in-transit': camera?.moving.value }" :code="point.memory.weatherCode" :focus="focus" />
      </span>
    </button>
    <template v-for="note in memories" :key="note.label.key">
    <button v-if="note.label.level !== 'day'" type="button" class="node-memory"
      :class="{ below: note.below, focused: note.label.key === selectedKey }" :disabled="note.alpha < .2 || note.label.level !== activeLevel"
      :aria-label="note.memory.label + '，' + note.memory.title + (note.label.level === 'month' ? '，查看月度概况' : '，展开长卷')"
      :style="{ left:note.label.x+'px', top:note.edge+'px', width:note.column+'px', opacity:note.alpha }"
      @click="handleMemoryClick(note.label, $event)">
      <span v-if="note.memory.cover && note.photoAlpha > .01" class="node-cover" :style="{ opacity: note.photoAlpha, '--arrival': entryDelay(note.label.x) }">
        <AppImage :src="note.memory.cover" alt="" ratio="3 / 2" />
      </span>
      <span v-if="(note.label.level === 'year' && (yearPreview?.key !== note.label.key || !note.memory.cover)) || (note.label.level === 'month' && note.memory.source === 'profile')" class="node-title" :title="note.memory.title">{{ note.memory.title }}</span>
    </button>
    <button v-if="note.label.level === 'day'" type="button" class="node-memory day-caption"
      :data-day-caption="note.label.key" :disabled="activeLevel !== 'day'" tabindex="-1"
      :aria-label="[note.memory.label, note.memory.title, note.memory.weatherCode && weatherLabels[note.memory.weatherCode], '查看当日记录'].filter(Boolean).join('，')"
      :style="{ left: note.label.x + 'px', top: (routeY(note.label.day) + 17) + 'px', width: note.column + 'px', opacity: note.alpha }"
      @click="handleDateClick(note.label, $event)">
      <span class="node-title" :title="note.memory.title">{{ note.memory.title }}</span>
      <WeatherLabel v-if="(note.label.key === selectedKey || !photoMotion) && note.column >= 36 && note.memory.weatherCode && routeY(note.label.day) + 92 < height - (previewLevel ? 0 : 46)"
        :code="note.memory.weatherCode" still class="day-weather" :class="{ compact: note.column < (note.memory.weatherCode === 'RAINBOW' ? 72 : 48) }" />
      <small v-if="note.memory.count > 1 && note.column >= 54 && routeY(note.label.day) + 106 < height - (previewLevel ? 0 : 46)">共 {{ note.memory.count }} 条</small>
    </button>
    </template>
    </section>
    <slot v-if="viewport" name="book" :viewport="viewport" :paper-ready="!!paper" />
    <span v-if="marking && starTarget" class="reading-mark" aria-hidden="true"
      :style="{ left: starTarget.x + 'px', top: starTarget.y + 'px' }" @animationend.self="emit('marked')">✦</span>
    <JourneyStar v-if="travelling && starSource && starTarget" :source="starSource"
      :class="{ clipped: starTarget.x < 0 || starTarget.x > width }"
      :target="starTarget" :sheet="paperSize" :clear-to-land="arrival === 'flight'" @landed="emit('landed')" />
    <button v-if="arrival === 'flight' || awakening" type="button" class="skip-starlight" @click="emit('finish')">
      跳过　×
    </button>
    </div>
    <button v-if="yearPreview" class="year-excerpt" :class="{ awakening }" :inert="!live" type="button" @click="emit('inspect', yearPreview)">
      <strong>{{ yearPreview.title }}</strong>
      <span v-if="yearPreview.summary && yearPreview.summary !== yearPreview.title">{{ yearPreview.summary }}</span>
      <small>{{ yearPreview.label }} · 查看年度概览 →</small>
    </button>
  </div>
</template>

<style scoped>
/* 同一定位盒：隐藏真实画布但不移除它，扉页纸背可继续读取节点与曲线的布局。 */
.journey-stage { position:relative; display:flex; flex-direction:column; min-height:0; flex:1; }
.journey-stage.preview { display:contents; }
.skip-starlight {
  position: absolute; bottom: calc(100% + 12px); right: 0; z-index: 5;
  min-height: 40px; border: 0; border-radius: 24px; padding: 0 15px;
  background: var(--surface); color: var(--ink-2); font: 550 14px var(--font-sans);
}
.skip-starlight:hover { background: var(--surface-raised); }
@media (pointer: coarse) { .skip-starlight { min-height: 44px; } }
.journey-stage:has(.awakening) .skip-starlight { animation: retire-skip .25s ease 1.8s both; }
.journey-stage:has(.awakening) .skip-starlight:focus-visible { animation: none; }
@keyframes retire-skip { to { opacity: 0; visibility: hidden; } }
.journey-viewport.covered, .year-excerpt[inert]:not(.awakening) { visibility:hidden; opacity:0; pointer-events:none; }
.journey-viewport {
  position:relative;
  isolation:isolate;
  flex:1;
  min-width:0;
  min-height:220px;
  overflow:hidden;
  touch-action:pan-y pinch-zoom;
  cursor:grab;
  user-select:none;
  border:1px solid color-mix(in srgb, var(--line) 74%, transparent);
  border-radius:var(--book-radius);
  background:
    radial-gradient(ellipse 68% 60% at 50% 46%, color-mix(in srgb, var(--surface) 78%, transparent), transparent 78%),
    linear-gradient(145deg, color-mix(in srgb, var(--accent-soft) 26%, transparent), transparent 48%);
  box-shadow:inset 0 0 140px color-mix(in srgb, var(--ink) 5%, transparent);
}
/* 标题区移出画布改为流式头部：曲线与封面不再可能压住标题 */
.journey-shell { position:relative; display:flex; flex-direction:column; gap:12px; flex:1; min-height:0; }
.journey-shell.book-layout { display:grid; grid-row:1 / 3; grid-template-rows:subgrid; grid-template-columns:minmax(0,1fr); gap:0; }
.book-layout .journey-intro { padding-bottom:var(--book-gap); }
.journey-intro { display:flex; align-items:flex-end; justify-content:space-between; gap:16px; padding-inline:6px; }
.chapter-title { min-width: 0; }
.chapter-title > :is(span, h1) { overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
@media (prefers-reduced-motion: no-preference) {
  :root:not(.reduce-motion) .chapter-title { animation: turn-chapter .4s ease-out; }
}
@keyframes turn-chapter { from { opacity: .15; translate: 0 5px; } }
.journey-intro > div > span { display:block; margin-bottom:8px; color:var(--warm); font:600 10px/1.5 var(--font-sans); letter-spacing:.17em; }
.journey-intro h1 { font:550 clamp(26px,3vw,40px)/1.2 var(--font-serif); letter-spacing:-.055em; }
.dragging { cursor:grabbing; }
.journey-viewport:has(.scene-steps) :is(.journey-label, .node-memory, .period-heading, .year-excerpt) {
  text-shadow: 0 1px 3px var(--bg), 0 0 9px var(--bg);
}
.journey-route { position:absolute; z-index:1; inset:0; width:100%; height:100%; pointer-events:none; fill:none; }
/* 为 SVG 两端沿用同一色彩空间，避免深浅主题插值时曲线闪成亮黄。 */
.journey-route { --paper-stroke:color-mix(in srgb,#95663c 48%,#997652); }
.route-line { stroke:color-mix(in srgb, var(--accent) 48%, var(--line-strong)); stroke-width:1.8; opacity:.68; stroke-linecap:round; }
.route-glow { stroke:var(--accent); stroke-width:9; stroke-opacity:.09; stroke-linecap:round; }
@media (prefers-reduced-motion: no-preference) {
  .opening :is(.route-glow, .route-line) {
    stroke-dasharray: 1;
    animation: ml-route-draw 1s linear both;
  }
  .opening .node-dot { animation: node-arrive .36s var(--ease-out) var(--arrival) backwards; }
  .opening .node-cover { animation: photo-rise .42s var(--ease-out) var(--arrival) backwards; }
  .resting .selected .node-dot::after {
    content: '';
    position: absolute;
    inset: -6px;
    border: 1px solid var(--warm);
    border-radius: inherit;
    animation: ripple .85s ease-out both;
  }
  .resting .focused .node-cover { animation: photo-settle .48s var(--ease-out) backwards; }
}
@keyframes node-arrive {
  from { scale: .2; opacity: 0; }
  65% { scale: 1.24; }
}
@keyframes photo-rise {
  from { translate: 0 7px; scale: .96; opacity: 0; }
}
@keyframes photo-settle { from { translate: 0 3px; } }
@keyframes ripple {
  from { scale: .84; opacity: .8; }
  to { scale: 2.25; opacity: 0; }
}
:root.dark .route-line { opacity:.72; }
:root.dark .route-glow { stroke-opacity:.16; }

.route-light { stroke:var(--accent); stroke-linecap:round; }
.opening .route-light, .dragging .route-light { opacity: 0; }
.route-light path {
  stroke-dasharray: .115 1.1;
  animation: thread 9s ease-in-out infinite;
}
.light-core { stroke-width:1.8; }
.light-halo { stroke-width:5; stroke-opacity:.13; }
@keyframes thread {
  0% { stroke-dashoffset: .12; opacity: 0; }
  12%, 60% { opacity: .93; }
  75%, 100% { stroke-dashoffset: -1; opacity: 0; }
}
[data-level="month"] .route-light { opacity:.65; }
@media (forced-colors:active), (prefers-reduced-motion:reduce) {
  .route-light { display:none; }
}
:root.reduce-motion .route-light { display:none; }
.journey-node { position:absolute; z-index:3; transform:translate(-50%,-50%); width:44px; height:44px; padding:0; border:0; background:none; color:var(--ink); transition:transform .18s var(--ease); }
:root:not(.reduce-motion) .journey-node:hover { transform:translate(-50%,-50%) scale(1.14); }
.node-dot { position:absolute; inset:17px; border:1.5px solid var(--line-strong); border-radius:50%; background:var(--bg); transition:box-shadow .2s var(--ease), border-color .2s var(--ease); }.day .node-dot { inset:19px; }.recorded .node-dot { border-color:var(--accent); background:var(--accent); }
.journey-node:hover .node-dot { box-shadow:0 0 0 7px var(--accent-soft); }
.milestone .node-dot { inset:18px; transform:rotate(45deg); border-radius:2px; background:var(--accent-blue); border-color:var(--accent-blue); }
.journey-label, .node-memory { position: absolute; z-index:3; padding: 0; border: 0; color: var(--ink); background: transparent; cursor: pointer; }
.journey-label { transform: translate(-50%, -50%); min-height: 26px; padding: 2px 0; font-family: var(--font-numeral); font-weight: 400; line-height: 1.3; white-space: nowrap; text-align: center; }
.node-memory { transform: translate(-50%, -100%); display: flex; flex-direction: column; align-items: center; gap: 6px; }
.node-memory.below { transform: translateX(-50%); flex-direction: column-reverse; }
.node-cover { position:relative; width:min(96px,84%); overflow:hidden; border:1px solid var(--line-strong); border-radius:11px; box-shadow:var(--shadow-panel); pointer-events:none; }
.node-cover :deep(.app-image) { border:none; }
.focused .node-cover { width:min(142px,98%); border-color:var(--warm); box-shadow:var(--shadow-card); }
.day-photo .node-cover {
  width:100%;
  border-radius:clamp(6px, .6vw, 10px);
  border-color:color-mix(in srgb, #d6ac64 calc(100% * var(--focus)), var(--line-strong));
  box-shadow:0 2px 7px #24193326;
}
.day-photo :deep(.app-image) { border-radius:inherit; }
.journey-label[data-label-level="day"]:enabled:is(:hover,:focus-visible) { text-decoration:underline; text-underline-offset:3px; }
.journey-label.current { color:var(--warm); font-weight:650; }

.period-heading { position:absolute; z-index:3; padding:4px 0; background:none; border:0; color:var(--ink-2); font:500 15px/1.45 var(--font-serif); white-space:nowrap; }
.kind-marks { display:inline-flex; gap:4px; align-items:center; position:absolute; bottom:calc(50% + 14px); left:50%; transform:translateX(-50%); }
.fold-mark { width:7px; height:10px; background:var(--warm); clip-path:polygon(0 0,100% 0,100% 100%,50% 72%,0 100%) }
.kind-marks i { display:block; width:6px; height:6px; background:currentColor; }
.kind-marks .diary { border-radius:50%; }
.kind-marks .event { transform:rotate(45deg); }

.diary { color:var(--mark-diary); }
.study { color:var(--mark-study); }
.event { color:var(--mark-event); }
:is(.day-caption, .below) .node-title { display:-webkit-box; -webkit-line-clamp:2; -webkit-box-orient:vertical; white-space:normal; overflow-wrap:anywhere; text-wrap:balance; }
.period-heading:hover span { text-decoration:underline; text-underline-offset:3px; }
.node-title { max-width: 100%; font: 400 13px/1.5 var(--font-sans); color: var(--ink-2); overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
.node-memory:hover .node-title { color: var(--accent-deep); text-decoration: underline; }
.journey-label:disabled, .node-memory:disabled, .journey-node:disabled { pointer-events: none; }
.journey-node.selected .node-dot {
  inset:12px; background:color-mix(in srgb,var(--surface) 82%,#986036); border:1px solid #c59250;
  border-radius:50%; transform:none; display:grid; place-items:center;
  box-shadow:0 0 0 3px color-mix(in srgb,var(--surface) 58%,transparent),0 0 11px #c3945469;
}
.node-star { width: 14px; height: 14px; fill: #a36b24; }
:root.dark .node-star { fill: #ffdda1; }
@media (max-width:680px), (max-height:700px) {
  .journey-intro { top:24px; left:22px; }
  .journey-intro h1 { font-size:30px; }
  .journey-intro p { display:none; }
}
@media (max-height:615px) {
  .journey-shell { gap:10px; }
  .journey-intro { align-items:center; }
  .chapter-title { display:flex; align-items:baseline; gap:8px; }
  .journey-intro .chapter-title > span { margin:0; }
  .journey-intro h1 { font-size:24px; }
  .journey-viewport:not(.miniature) { min-height:0; }
}
.day-caption { transform:translateX(-50%); gap:2px; }
.day-caption small { color:var(--muted); font:var(--type-meta); }
.miniature:is([data-level="month"], [data-level="year"]) .node-cover { max-width:124px; }
.journey-viewport.miniature { min-height:350px; flex:none; cursor:default; }
@media (max-width:420px) {
  .journey-intro { gap:6px; padding-inline:2px; }
  .journey-intro h1 { font-size:clamp(21px,6.4vw,26px); }
}
.year-excerpt {
  border: 0;
  background: transparent;
  padding: 0;
  position: absolute;
  left: 50%;
  bottom: clamp(16px, 5%, 50px);
  width: min(88%, 560px);
  grid-template-columns: minmax(0, 1fr);
  display: grid;
  justify-items: center;
  gap: 7px;
  transform: translateX(-50%);
  text-align: center;
  color: var(--ink);
  cursor: pointer;
}
.year-excerpt strong, .year-excerpt span { max-width:100%; overflow:hidden; white-space:nowrap; text-overflow:ellipsis; }
.year-excerpt strong { font:600 clamp(18px, 1.6vw, 23px)/1.45 var(--font-serif); }
.year-excerpt span { font:var(--type-meta); color:var(--ink-2); }
.year-excerpt small { font:var(--type-meta); color:var(--accent-deep); }
.year-excerpt:hover small { text-decoration:underline; }
.day-weather { white-space: nowrap; font-size: 12px; gap: 3px; }
.day-weather :deep(svg) { width: 16px; height: 16px; }
.day-weather.compact { max-width:100%; white-space:normal; overflow-wrap:anywhere; }
.day-weather.compact :deep(svg) { display:none; }
/* 同一张印刷图用于铺开的纸和弯折的纸背。照片和记录不参与翻页复制。 */
.print-copy { position:absolute; top:0; height:100%; border:1px solid transparent; isolation:isolate; }
.reading-mark {
  position:absolute; z-index:8; pointer-events:none; translate:-50% -50%;
  color:#ffdf99; font:24px/1 serif; text-shadow:0 0 12px #ffc756;
  animation:mark-page .48s ease-in both;
}
.reading-mark::before {
  content:''; position:absolute; bottom:86%; height:68px; left:50%; width:1px;
  background:linear-gradient(transparent,currentColor);
}
@keyframes mark-page {
  from { opacity:0; transform:translateY(-76px) }
  45% { opacity:1 }
  80% { transform:translateY(0); opacity:1 }
  to { opacity:0; transform:scale(.45) }
}
:root:not(.dark) .printed {
  --ink:#443634; --ink-2:#645046; --muted:#695850; --warm:#985023;
  --accent:#95663c; --accent-deep:#743b1b; --surface:#faf1de; --bg:#faf1de;
  --line-strong:#997652; --accent-blue:#6b6057;
}
.printed :is(.journey-label,.period-heading) { text-shadow:none }
.printed :is(.node-memory,.kind-marks,.node-star,.period-heading) { visibility:hidden }
.printed .journey-node:not(.selected) .node-dot {
  inset:18px; border:1px solid #997652; border-radius:50%; background:var(--surface);
  box-shadow:none; transform:none;
}
.printed .journey-node.selected .node-dot {
  inset: 16px; background:var(--surface); border:2px solid var(--warm); box-shadow:0 0 0 3px var(--line);
}
.printed :is(.journey-node,.node-memory,.node-cover,.node-dot) { transition:none }
.printed::before, .journey-viewport:is(.printed,.awakening,.drying)::after {
  content:''; position:absolute; inset:0; pointer-events:none;
}
.printed::before {
  z-index:0;
  background: var(--texture), var(--paper-impression,none) center / 100% 100% no-repeat, var(--paper-stock);
}
.journey-viewport.printed::before { z-index: 1; }
.journey-viewport.printed :deep(.journey-scenery) { visibility: hidden; }
.journey-viewport:is(.printed,.awakening,.drying)::after {
  z-index:4;
  background:var(--paper-fold);
}
.journey-viewport.single::after { background:none }
.journey-viewport:is(.marking,.drying) .node-star { visibility:hidden }
.drying::after { animation: bind-spine .62s ease-in-out .55s both; }
.drying .route-line { animation: print-route .67s ease .29s forwards; }
.drying .journey-label { animation: print-label .4s ease var(--wake-at,0ms) forwards; }
.drying .node-dot { animation: print-dot .4s ease var(--wake-at,0ms) forwards; }
.drying :is(.period-heading,.kind-marks,.node-memory) { animation: store-record .32s ease var(--wake-at,0ms) forwards; }
@keyframes bind-spine { from { opacity:0 } }
@keyframes print-route { to { stroke:var(--paper-stroke) } }
@keyframes print-label { to { color:#53413a; text-shadow:none } }
@keyframes print-dot { to { background:#f8efdb; border-color:#997652; box-shadow:none } }
@keyframes store-record { to { opacity:0 } }
.awakening::after { animation: lift-spine 1.7s ease-in-out .18s both }
.awakening .route-line { animation: ink-to-route 1.5s ease .36s backwards; }
.awakening .journey-label { animation: ink-to-label 1.2s ease .42s backwards; }
.awakening .period-heading { animation: wake-details .45s ease-out 2.2s backwards; }
.awakening .node-memory { animation: wake-memory .5s ease-out var(--wake-at,1.1s) backwards; pointer-events:none; }
.awakening .kind-marks { animation: wake-details .4s ease-out var(--wake-at,1.1s) backwards; }
.awakening .journey-node:not(.selected) .node-dot { animation: node-glint .58s ease-out var(--ray-at,0ms) backwards; }
.awakening .selected .node-dot { animation: node-land .75s ease-out both; }
.year-excerpt.awakening { animation: wake-details .47s ease-out 2.28s both; }
@keyframes lift-spine { to { opacity:0 } }
@keyframes wake-details { from { opacity:0 } }
@keyframes wake-memory { from { opacity:0; translate:0 3px; } }
@keyframes ink-to-route { from { stroke:var(--paper-stroke); } }
@keyframes ink-to-label { from { color:#53413a; text-shadow:none; } }
@keyframes node-glint {
  0% { background:#f7eddb; box-shadow:0 0 0 1px #9f8462; }
  25% { background:#ffe6ac; box-shadow:0 0 14px 4px #f6cb7894; }
}
@keyframes node-land { from { box-shadow:0 0 0 3px #fdf0c6,0 0 16px 6px #ffbf587e; } }
</style>
