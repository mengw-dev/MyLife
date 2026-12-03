<script setup lang="ts">
import { timelineScene } from '../composables/useJourneyPreferences'
import { computed, onBeforeUnmount, onMounted, ref } from 'vue'
import { ENTRY_LABELS } from '../types/timeline'
import AppImage from '@/shared/components/AppImage.vue'
import type { useJourneyCamera } from '../composables/useJourneyCamera'
import type { JourneyMemory } from '../types/journey'
import { calendar, detailLevel, layoutLabels, pathY, period, screenX, smooth, timeAt, visibleTicks, type TimeTick } from '../utils/journeyTime'

const props = defineProps<{ camera: ReturnType<typeof useJourneyCamera>; memory: (day: number, level: TimeTick['level']) => JourneyMemory }>()
const emit = defineEmits<{ resize: [width: number]; focus: [tick: TimeTick]; inspect: [tick: Pick<TimeTick, 'day' | 'level'>] }>()
const viewport = ref<HTMLElement>(), width = ref(900), height = ref(400)
const metricsRevision = ref(0)
let fontFamily = 'Georgia, "Times New Roman", serif'
const context = document.createElement('canvas').getContext('2d')!
const labelWidths = new Map<string, number>()
function measureViewport(text: string, size: number) {
  const key = `${size}:${text}`
  const cached = labelWidths.get(key)
  if (cached !== undefined) return cached
  context.font = `${size}px ${fontFamily}`
  const measured = context.measureText(text).width + 2
  if (labelWidths.size >= 512) labelWidths.clear()
  labelWidths.set(key, measured)
  return measured
}
const ticks = computed(() => visibleTicks(props.camera.position.value, width.value).map(tick => {
  const memory = props.memory(tick.day, tick.level)
  const meaningfulYear = tick.level === 'year' && memory.status === 'ready' && memory.source !== 'empty'
  const recordedDay = tick.level === 'day' && memory.count > 0
  const visibleLevel = detailLevel(props.camera.position.value.scale)
  const parentLabel = (visibleLevel === 'day' && tick.level !== 'day') || (visibleLevel === 'month' && tick.level === 'year')
  let labelOpacity = meaningfulYear || recordedDay ? tick.opacity : tick.labelOpacity
  if (parentLabel) labelOpacity = 0
  return { ...tick, labelOpacity, opacity: parentLabel ? 0 : tick.opacity,
    priority: meaningfulYear || recordedDay ? 100 : tick.priority,
    x: screenX(tick.day, props.camera.position.value, width.value),
    y: pathY(tick.day, props.camera.position.value.scale, height.value), memory }
}))
const activeLevel = computed(() => detailLevel(props.camera.position.value.scale))
const selectedKey = computed(() => period(props.camera.position.value.center, activeLevel.value).key)
const labels = computed(() => {
  void metricsRevision.value
  return layoutLabels(ticks.value, props.camera.position.value, width.value, height.value, measureViewport)
})
// Label each visible run once. Drilling, panning and direct links share the same calendar context.
const headings = computed(() => {
  const level = activeLevel.value
  if (level === 'year') return []
  const parent = level === 'day' ? 'month' : 'year'
  const camera = props.camera.position.value
  const first = period(timeAt(0, camera, width.value), parent)
  const right = timeAt(width.value, camera, width.value)
  const groups: { day: number; level: typeof parent; text: string; fullLabel: string; left: number; boundary: number; top: number }[] = []
  let range = first
  while (range.start <= right) {
    const date = calendar(range.start)
    const showYear = range.start === first.start || date.month === 1
    const fullLabel = parent === 'year' ? `${date.year} 年` : `${date.year} 年 ${date.month} 月`
    const text = parent === 'month' && !showYear ? `${date.month} 月` : fullLabel
    const boundary = screenX(range.start, camera, width.value)
    const left = Math.max(8, Math.min(boundary, width.value - measureViewport(text, 15) - 8))
    const y = pathY(timeAt(left, camera, width.value), camera.scale, height.value)
    const previous = groups.at(-1)
    const stagger = previous && left < previous.left + measureViewport(previous.text, 15) + 12 ? 26 : 0
    groups.push({ day:range.start, level:parent, text, fullLabel, left, boundary, top:y + (level === 'day' ? 20 + stagger : -62 - stagger) })
    const next = period(range.end, parent)
    if (next.start <= range.start) break
    range = next
  }
  return groups
})
const hittable = computed(() => new Set(labels.value.filter(t => t.labelOpacity > .2).map(t => t.level + t.key)))
const memories = computed(() => {
  const byKey = new Map(ticks.value.map(t => [t.key, t.memory]))
  const scale = props.camera.position.value.scale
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
    const alpha = label.labelOpacity * smooth(42, 68, spacing)
    if (alpha < .35) return []
    const available = daySpacing.get(label.key) ?? spacing
    const column = Math.min(label.level === 'day' ? 176 : 152, available - 14, 2 * Math.min(label.x, width.value - label.x) - 6)
    if (column < 44) return []
    const below = label.level === 'month'
    const edge = label.y + (below ? 1 : -1) * (label.height / 2 + 5)
    const room = below ? height.value - edge : edge
    const photoSpace = label.level === 'day'
      ? (label.key === selectedKey.value ? smooth(44, 72, column) : smooth(100, 148, column))
      : smooth(112, 168, spacing)
    const photoAlpha = photoSpace * smooth(82, 116, room)
    if (label.level === 'month' && memory.source !== 'profile' && photoAlpha <= .01) return []
    return [{ label, memory, alpha, column, edge, below, photoAlpha }]
  })
})
const path = computed(() => {
  const camera = props.camera.position.value
  let d = ''
  for (let x = -24; x <= width.value + 24; x += 12) d += `${d ? ' L' : 'M'}${x},${pathY(timeAt(x, camera, width.value), camera.scale, height.value).toFixed(2)}`
  return d
})
function handleTickClick(tick: TimeTick, e: MouseEvent) {
  if (props.camera.shouldSuppressClick(e)) return
  viewport.value?.focus({ preventScroll: true })
  emit('focus', tick)
}
function handleMemoryClick(tick: TimeTick, event: MouseEvent) {
  if (tick.level !== 'month') {
    handleTickClick(tick, event)
    return
  }
  if (!props.camera.shouldSuppressClick(event)) emit('inspect', tick)
}
function handleTimelineKeydown(e: KeyboardEvent) {
  if (e.ctrlKey || e.metaKey || (e.target as Element).closest('input,textarea,select')) return
  if (!['ArrowLeft', 'ArrowRight', '+', '=', '-', 'Escape'].includes(e.key)) return
  e.preventDefault()
  if (e.key === 'ArrowLeft' || e.key === 'ArrowRight') props.camera.panByPixels(width.value * (e.key === 'ArrowLeft' ? -.45 : .45))
  else if (e.key === 'Escape') props.camera.cancelCameraInteraction()
  else props.camera.zoomByFactor(e.key === '-' ? 1 / 1.8 : 1.8)
}
let observer: ResizeObserver | undefined
onMounted(() => {
  const element = viewport.value!
  fontFamily = getComputedStyle(element).getPropertyValue('--font-numeral') || fontFamily
  labelWidths.clear()
  void document.fonts.ready.then(() => {
    labelWidths.clear()
    metricsRevision.value++
  })
  element.addEventListener('wheel', props.camera.handleWheel, { passive: false })
  observer = new ResizeObserver(([entry]) => {
    width.value = entry.contentRect.width; height.value = entry.contentRect.height; emit('resize', width.value)
  })
  observer.observe(element)
})
onBeforeUnmount(() => { observer?.disconnect(); viewport.value?.removeEventListener('wheel', props.camera.handleWheel) })
</script>

<template>
  <section ref="viewport" class="journey-viewport" :class="{ dragging: camera.dragging.value }" tabindex="0"
    aria-label="人生时间线，滚轮缩放，左右拖动浏览；可在操作帮助使用辅助导航"
    :data-scale="camera.position.value.scale" :data-center="camera.position.value.center" :data-level="activeLevel"
    @pointerdown="camera.handlePointerDown" @pointermove="camera.handlePointerMove" @pointerup="camera.handlePointerEnd" @pointercancel="camera.handlePointerEnd" @lostpointercapture="camera.handlePointerEnd" @keydown="handleTimelineKeydown">
    <div v-if="timelineScene === 'lake' && activeLevel !== 'day'" class="shoreline lake-art" aria-hidden="true"></div>
    <svg class="journey-route" aria-hidden="true"><path :d="path" />
      <line v-for="group in headings" :key="group.day" :x1="group.boundary" :x2="group.boundary"
        :y1="pathY(group.day,camera.position.value.scale,height)-5" :y2="pathY(group.day,camera.position.value.scale,height)+10" stroke="var(--line-strong)" /></svg>
    <button v-for="group in headings" :key="group.day" type="button" class="period-heading"
      :style="{left:group.left+'px', top:group.top+'px'}"
      :aria-label="'查看' + group.fullLabel + '概览'" @click="!camera.shouldSuppressClick($event) && $emit('inspect', group)">
      <span>{{ group.text }}</span>
    </button>
    <template v-for="tick in ticks" :key="tick.level + tick.key">
      <button v-if="tick.x >= 22 && tick.x <= width - 22" class="journey-node"
        :class="[tick.level, { recorded: tick.memory.count > 0 || tick.memory.source === 'profile', milestone: tick.level !== 'year' && tick.memory.eventCount > 0, selected: tick.key === selectedKey }]"
        :style="{ left: tick.x + 'px', top: tick.y + 'px', opacity: tick.opacity }"
        :disabled="tick.level !== activeLevel || !hittable.has(tick.level + tick.key)" :tabindex="tick.level === activeLevel && hittable.has(tick.level + tick.key) ? 0 : -1"
        :aria-pressed="tick.key === selectedKey"
        :aria-label="`${tick.memory.label}，${tick.memory.title}，${tick.level === 'day' ? tick.memory.kinds.map(k => ENTRY_LABELS[k.type] + k.count + '条').join('，') : ''}，${tick.level === 'day' ? '选择这一天' : '走近这段时间'}`"
        :data-time="tick.key" @click="handleTickClick(tick, $event)">
        <span v-if="tick.level === 'day' && tick.memory.kinds.length" class="kind-marks">
          <i v-for="kind in tick.memory.kinds" :key="kind.type" :class="kind.type" />
        </span>
        <span v-else class="node-dot" />
      </button>
    </template>
    <button v-for="label in labels" :key="label.level + label.key" type="button" class="journey-label"
      :disabled="label.level !== activeLevel || label.labelOpacity < .2" tabindex="-1"
      :data-label-time="label.key" :data-label-level="label.level" @click="handleTickClick(label, $event)"
      :style="{ left:label.x+'px', top:label.y+'px', width:label.width+'px', fontSize:label.fontSize+'px', opacity:label.labelOpacity }">{{ label.label }}</button>
    <button v-for="note in memories" :key="note.label.key" type="button" class="node-memory"
      :class="{ below: note.below, 'day-note': note.label.level === 'day', 'focused-year': note.label.level === 'year' && note.label.key === selectedKey }" :disabled="note.alpha < .2 || note.label.level !== activeLevel"
      :aria-label="note.memory.label + '，' + note.memory.title + (note.label.level === 'month' ? '，查看月度概况' : note.label.level === 'day' ? '，查看当天记录' : '，展开时间线')"
      :style="{ left:note.label.x+'px', top:note.edge+'px', width:note.column+'px', opacity:note.alpha }"
      @click="handleMemoryClick(note.label, $event)">
      <AppImage v-if="note.memory.cover && note.photoAlpha > .01" class="node-cover" :style="{opacity:note.photoAlpha}"
        :src="note.memory.cover" alt="" ratio="4 / 3" />
      <span v-if="note.label.level !== 'month' || note.memory.source === 'profile'" class="node-title" :title="note.memory.title">{{ note.memory.title }}</span>
    </button>
  </section>
</template>

<style scoped>
.journey-viewport { position:relative; min-width:0; min-height:220px; overflow:hidden; touch-action:pan-y pinch-zoom; cursor:grab; user-select:none; border-radius:20px;  }
.dragging { cursor:grabbing; }.journey-route { position:absolute; inset:0; width:100%; height:100%; pointer-events:none; }.journey-route path { fill:none; stroke:var(--line-strong); stroke-width:1.6; opacity:.5; }
.journey-node { position:absolute; transform:translate(-50%,-50%); width:44px; height:44px; padding:0; border:0; background:none; color:var(--ink); }
.node-dot { position:absolute; inset:17px; border:1.5px solid var(--line-strong); border-radius:50%; background:var(--bg); }.day .node-dot { inset:19px; }.recorded .node-dot { border-color:var(--accent); background:var(--accent); }
.milestone .node-dot { inset:18px; transform:rotate(45deg); border-radius:2px; background:var(--accent-blue); border-color:var(--accent-blue); }
.journey-label, .node-memory { position: absolute; padding: 0; border: 0; color: var(--ink); background: transparent; cursor: pointer; }
.journey-label { transform: translate(-50%, -50%); font-family: var(--font-numeral); font-weight: 400; line-height: 1.3; white-space: nowrap; text-align: center; }
.node-memory { transform: translate(-50%, -100%); display: flex; flex-direction: column; align-items: center; gap: 6px; }
.node-memory.below { transform: translateX(-50%); flex-direction: column-reverse; }
.node-cover { width: min(78px, 85%); pointer-events: none; }
.shoreline {
  position:absolute; inset:45% 0 0; pointer-events:none; opacity:.32;
  background-size:225% auto; background-position:left 53%; background-repeat:no-repeat;
  mask-image:radial-gradient(ellipse 62% 50% at 50% 50%, black 15%, transparent 99%);
}
[data-level="month"] .shoreline { opacity:.14; }
@media (min-width:600px) and (min-height:600px) { .focused-year .node-cover { width:min(120px,88%); } }
@media (forced-colors:active) { .shoreline { display:none; } }
.period-heading { position:absolute; padding:4px 0; background:none; border:0; color:var(--ink-2); font:500 15px/1.45 var(--font-serif); white-space:nowrap; }
.kind-marks { display:inline-flex; gap:4px; align-items:center; position:absolute; top:50%; left:50%; transform:translate(-50%,-50%); background:var(--bg); border-radius:8px; padding:2px 3px; }
.kind-marks i { display:block; width:6px; height:6px; background:currentColor; }
.kind-marks .diary { border-radius:50%; }
.kind-marks .event { transform:rotate(45deg); }
.selected .kind-marks { box-shadow:0 0 0 3px var(--accent-soft); }
.diary { color:var(--mark-diary); }
.study { color:var(--mark-study); }
.event { color:var(--mark-event); }
:is(.day-note, .below) .node-title { display:-webkit-box; -webkit-line-clamp:2; -webkit-box-orient:vertical; white-space:normal; overflow-wrap:anywhere; text-wrap:balance; }
.period-heading:hover span { text-decoration:underline; text-underline-offset:3px; }
.node-title { max-width: 100%; font: 400 13px/1.5 var(--font-sans); color: var(--ink-2); overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
.node-memory:hover .node-title { color: var(--accent-deep); text-decoration: underline; }
.journey-label:disabled, .node-memory:disabled, .journey-node:disabled { pointer-events: none; }
.selected.recorded .node-dot { box-shadow:0 0 0 7px var(--accent-soft); border-color:var(--accent); }
</style>
