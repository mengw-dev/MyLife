<script setup lang="ts">
import { onBeforeUnmount, onMounted, shallowRef } from 'vue'
import { starShape, type StarSource } from '@/modules/yearbook/components/opening/yearbookStar'
import {
  flightMs, smooth, starFlight,
  type PaperSize, type Point,
} from './starlightTiming'

const props = defineProps<{
  sheet: PaperSize
  source: StarSource
  target: Point
  clearToLand: boolean
}>()
const emit = defineEmits<{ landed: [] }>()
const progress = shallowRef(0)
const dust = Array.from({ length: 10 }, (_, index) => ({
  offset: (index + 1) * .012,
  x: Math.sin(index * 4.28) * (3 + index * .8),
  y: Math.cos(index * 5.18) * (2 + index * .65),
  radius: 1.2 - index * .074,
}))
function trace(offset = 0) {
  const t = progress.value - offset
  return starFlight(props.source, props.target, props.sheet, t)
}
let frame = 0
function startFlight() {
  cancelAnimationFrame(frame)
  progress.value = 0
  const duration = flightMs
  let previous = performance.now(), elapsed = 0
  function fly(now: number) {
    // 序章首绘偶有掉帧，不能因此把图案直接跳到时间节点。
    elapsed += Math.min(36, Math.max(0, now - previous))
    previous = now
    elapsed = Math.min(props.clearToLand ? duration : .79 * duration, elapsed)
    progress.value = elapsed / duration
    if (elapsed === duration) {
      frame = requestAnimationFrame(() => emit('landed'))
    } else frame = requestAnimationFrame(fly)
  }
  frame = requestAnimationFrame(fly)
}
onMounted(startFlight)
onBeforeUnmount(() => cancelAnimationFrame(frame))
</script>

<template>
  <svg class="journey-star" aria-hidden="true" :width="sheet.width" :height="sheet.height"
    :viewBox="`0 0 ${sheet.width} ${sheet.height}`">
    <g class="tail">
      <circle v-for="(fleck, index) in dust" :key="index"
        :cx="trace(fleck.offset).x + fleck.x" :cy="trace(fleck.offset).y + fleck.y"
        :r="fleck.radius" :opacity=".73 * smooth((progress - fleck.offset) * 13) * (1 - smooth((progress - .81) / .17))" />
    </g>
    <g :transform="`translate(${trace().x} ${trace().y}) rotate(${trace().angle}) scale(${trace().radius / 13})`">
      <path class="flying-star" :d="starShape" />
    </g>
  </svg>
</template>

<style scoped>
.journey-star { position: absolute; inset: 1px 0 0 1px; overflow: visible; z-index: 8; pointer-events: none; }
.journey-star.clipped { overflow:hidden; }
.tail { fill: #eaa353; }
.flying-star {
  fill: #fff6c6; stroke: #a75c20; stroke-width: .55;
  filter: drop-shadow(0 0 3px #efa535) drop-shadow(0 0 8px #ed9c1ca3);
}
</style>
