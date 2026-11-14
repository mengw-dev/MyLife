<script setup lang="ts">
import { computed, onBeforeUnmount, onMounted, ref } from 'vue'
import AppImage from '@/shared/components/AppImage.vue'
import type { useJourneyCamera } from '../composables/useJourneyCamera'
import type { JourneyMemory } from '../types/journey'
import { detailLevel, layoutLabels, pathY, period, screenX, smooth, timeAt, visibleTicks, type TimeTick } from '../utils/journeyTime'

const props = defineProps<{ camera: ReturnType<typeof useJourneyCamera>; memory: (day: number, level: TimeTick['level']) => JourneyMemory }>()
const emit = defineEmits<{ resize: [width: number]; focus: [tick: TimeTick] }>()
const viewport = ref<HTMLElement>(), width = ref(900), height = ref(400)
const metricsRevision = ref(0)
let fontFamily = 'Georgia, "Times New Roman", serif'
const context = document.createElement('canvas').getContext('2d')!
function measure(text: string, size: number) {
  context.font = `${size}px ${fontFamily}`
  return context.measureText(text).width + 2
}
const ticks = computed(() => visibleTicks(props.camera.position.value, width.value).map(tick => {
  const memory = props.memory(tick.day, tick.level)
  const meaningfulYear = tick.level === 'year' && memory.status === 'ready' && memory.source !== 'empty'
  return { ...tick, labelOpacity: meaningfulYear ? tick.opacity : tick.labelOpacity,
    priority: meaningfulYear ? 100 : tick.priority,
    x: screenX(tick.day, props.camera.position.value, width.value),
    y: pathY(tick.day, props.camera.position.value.scale, height.value), memory }
}))
const activeLevel = computed(() => detailLevel(props.camera.position.value.scale))
const selectedKey = computed(() => period(props.camera.position.value.center, activeLevel.value).key)
const labels = computed(() => {
  void metricsRevision.value
  return layoutLabels(ticks.value, props.camera.position.value, width.value, height.value, measure)
})
const hittable = computed(() => new Set(labels.value.filter(t => t.labelOpacity > .2).map(t => t.level + t.key)))
const memories = computed(() => ticks.value.filter(t => t.memory.source !== 'empty' && t.memory.status === 'ready' && t.level !== 'day').map(t => {
  const scale = props.camera.position.value.scale
  const alpha = t.level === 'year' ? t.opacity * smooth(180, 240, scale * 365) : t.opacity * smooth(160, 230, scale * 30) * (1 - smooth(12, 36, scale))
  return { ...t, alpha, top: t.y + (t.level === 'year' ? -148 : 80) }
}).filter(t => t.alpha > .01 && t.x > 90 && t.x < width.value - 90 && t.top >= 8 && t.top + 160 < height.value))
const path = computed(() => {
  const camera = props.camera.position.value
  let d = ''
  for (let x = -24; x <= width.value + 24; x += 12) d += `${d ? ' L' : 'M'}${x},${pathY(timeAt(x, camera, width.value), camera.scale, height.value).toFixed(2)}`
  return d
})
function click(tick: TimeTick, e: MouseEvent) {
  if (props.camera.suppressed(e)) return
  viewport.value?.focus({ preventScroll: true })
  emit('focus', tick)
}
function keydown(e: KeyboardEvent) {
  if (e.ctrlKey || e.metaKey || (e.target as Element).closest('input,textarea,select')) return
  if (!['ArrowLeft', 'ArrowRight', '+', '=', '-', 'Escape'].includes(e.key)) return
  e.preventDefault()
  if (e.key === 'ArrowLeft' || e.key === 'ArrowRight') props.camera.pan(width.value * (e.key === 'ArrowLeft' ? -.45 : .45))
  else if (e.key === 'Escape') props.camera.cancel()
  else props.camera.zoom(e.key === '-' ? 1 / 1.8 : 1.8)
}
let observer: ResizeObserver | undefined
onMounted(() => {
  const element = viewport.value!
  fontFamily = getComputedStyle(element).getPropertyValue('--font-numeral') || fontFamily
  void document.fonts.ready.then(() => { metricsRevision.value++ })
  element.addEventListener('wheel', props.camera.wheel, { passive: false })
  observer = new ResizeObserver(([entry]) => {
    width.value = entry.contentRect.width; height.value = entry.contentRect.height; emit('resize', width.value)
  })
  observer.observe(element)
})
onBeforeUnmount(() => { observer?.disconnect(); viewport.value?.removeEventListener('wheel', props.camera.wheel) })
</script>

<template>
  <section ref="viewport" class="journey-viewport" :class="{ dragging: camera.dragging.value }" tabindex="0"
    aria-label="人生时间线，滚轮缩放，左右拖动浏览；可在操作帮助使用辅助导航"
    :data-scale="camera.position.value.scale" :data-center="camera.position.value.center" :data-level="activeLevel"
    @pointerdown="camera.down" @pointermove="camera.move" @pointerup="camera.up" @pointercancel="camera.up" @lostpointercapture="camera.up" @keydown="keydown">
    <svg class="journey-route" aria-hidden="true"><path :d="path" /></svg>
    <template v-for="tick in ticks" :key="tick.level + tick.key">
      <button v-if="tick.x >= 22 && tick.x <= width - 22" class="journey-node"
        :class="[tick.level, { recorded: tick.memory.count > 0, selected: tick.key === selectedKey }]"
        :style="{ left: tick.x + 'px', top: tick.y + 'px', opacity: tick.opacity }"
        :disabled="tick.level !== activeLevel || !hittable.has(tick.level + tick.key)" :tabindex="tick.level === activeLevel && hittable.has(tick.level + tick.key) ? 0 : -1"
        :aria-pressed="tick.key === selectedKey"
        :aria-label="`${tick.memory.label}，${tick.memory.title}，${tick.level === 'day' ? '选择这一天' : '走近这段时间'}`"
        :data-time="tick.key" @click="click(tick, $event)">
        <span class="node-dot" />
      </button>
    </template>
    <span v-for="label in labels" :key="label.level + label.key" class="journey-label" aria-hidden="true"
      :data-label-time="label.key" :data-label-level="label.level"
      :style="{ left:label.x+'px', top:label.y+'px', width:label.width+'px', fontSize:label.fontSize+'px', opacity:label.labelOpacity }">{{ label.label }}</span>
    <div v-for="memory in memories" :key="memory.level + memory.key" class="node-memory" :class="memory.level" aria-hidden="true"
      :style="{left:memory.x+'px',top:memory.top+'px',opacity:memory.alpha}">
      <AppImage v-if="memory.memory.cover" class="node-cover" :src="memory.memory.cover" alt="" ratio="4 / 3" />
      <span class="node-title">{{ memory.memory.title }}</span>
    </div>
    <div class="camera-marker" aria-hidden="true" />
  </section>
</template>

<style scoped>
.journey-viewport { position:relative; min-width:0; min-height:300px; overflow:hidden; touch-action:pan-y pinch-zoom; cursor:grab; user-select:none; border-radius:20px; background:radial-gradient(ellipse at 50% 50%,var(--accent-soft),transparent 67%); }
.dragging { cursor:grabbing; }.journey-route { position:absolute; inset:0; width:100%; height:100%; pointer-events:none; }.journey-route path { fill:none; stroke:var(--accent); stroke-width:1.6; opacity:.5; }
.journey-node { position:absolute; transform:translate(-50%,-50%); width:44px; height:44px; padding:0; border:0; background:none; color:var(--ink); }
.node-dot { position:absolute; inset:17px; border:1.5px solid var(--line-strong); border-radius:50%; background:var(--bg); }.day .node-dot { inset:19px; }.recorded .node-dot { border-color:var(--accent); background:var(--accent); }
.journey-label { position:absolute; transform:translate(-50%,-50%); font-family:var(--font-numeral); font-weight:400; line-height:1.3; white-space:nowrap; text-align:center; pointer-events:none; }
.node-memory { position:absolute; width:160px; height:160px; transform:translateX(-50%); pointer-events:none; }.node-cover { position:absolute; left:44px; top:0; width:72px; }.node-title { position:absolute; left:0; right:0; top:120px; font-size:12px; text-align:center; overflow:hidden; text-overflow:ellipsis; white-space:nowrap; }.node-memory.month .node-title { top:66px; }
.selected .node-dot { box-shadow:0 0 0 7px var(--accent-soft); border-color:var(--accent); }
.camera-marker { position:absolute; left:50%; bottom:8px; height:18px; border-left:1px solid var(--accent); opacity:.35; pointer-events:none; }
</style>
