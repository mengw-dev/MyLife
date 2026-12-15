<script setup lang="ts">
import { onBeforeUnmount, onMounted, ref, useId } from 'vue'
import { raySpeed, type Point } from './opening/starlightTiming'

const props = defineProps<{ path: string; origin: Point; start: number; end: number; routeY: (x: number) => number }>()
const group = ref<SVGGElement>()
const id = 'page-light-' + useId()
const trail = Math.max(52, Math.min(138, (props.end - props.start) * .17))
const rays = [props.start, props.end].map((edge, index) => {
  const direction = index ? 1 : -1
  return { id: id + '-' + index, tail: props.origin.x - direction * trail, direction, edge }
})

let frame = 0
onMounted(() => {
  const gradients = group.value!.querySelectorAll('linearGradient')
  const sparks = group.value!.querySelectorAll<SVGCircleElement>('.wave-tip')
  const start = performance.now()
  function advance(now: number) {
    const distance = (now - start) * raySpeed
    gradients.forEach((gradient, i) => {
      const ray = rays[i]
      const offset = ray.direction * distance
      const x = props.origin.x + offset
      gradient.setAttribute('gradientTransform', `translate(${offset} 0)`)
      sparks[i].setAttribute('cx', String(x))
      sparks[i].setAttribute('cy', String(props.routeY(x)))
      sparks[i].setAttribute('opacity', x >= props.start && x <= props.end ? '.95' : '0')
    })
    if (rays.some(ray => distance < Math.abs(ray.edge - props.origin.x) + trail)) frame = requestAnimationFrame(advance)
  }
  advance(start)
})
onBeforeUnmount(() => cancelAnimationFrame(frame))
</script>

<template>
  <g ref="group" class="page-light">
    <defs>
      <linearGradient v-for="ray in rays" :key="ray.id" :id="ray.id" gradientUnits="userSpaceOnUse"
        :x1="ray.tail" :x2="origin.x + ray.direction * 12" y1="0" y2="0">
        <stop stop-color="#d8a45d" stop-opacity="0" />
        <stop offset=".58" stop-color="#efab50" />
        <stop offset=".90" stop-color="#fff2c0" />
        <stop offset="1" stop-color="#f8cd7e" stop-opacity="0" />
      </linearGradient>
    </defs>
    <g v-for="ray in rays" :key="ray.id" :stroke="'url(#' + ray.id + ')'">
      <path :d="path" stroke-width="12" opacity=".16" />
      <path :d="path" stroke-width="5.5" opacity=".37" />
      <path :d="path" stroke-width="2.3" stroke-linecap="round" />
      <circle class="wave-tip" :cx="origin.x" :cy="origin.y" r="2.9" fill="#ffedb4" stroke="none" opacity="0" />
    </g>
    <g :transform="`translate(${origin.x} ${origin.y})`" class="star-impact">
      <circle class="ripple" r="38" />
      <circle class="ripple second" r="29" />
      <circle v-for="n in 7" :key="n" class="star-dust" :r="n % 3 ? 1.25 : 1.85"
        :cx="Math.cos(n * 2.4) * (12 + n * 3.1)" :cy="Math.sin(n * 2.4) * (12 + n * 2.6)" />
    </g>
  </g>
</template>

<style scoped>
.wave-tip { filter: drop-shadow(0 0 4px #f6b75d); }
.ripple { fill: none; stroke: #e1a652; stroke-width: 1.4; animation: disperse .85s ease-out both; }
.ripple.second { animation-delay: .095s; }
.star-dust { fill: #f4bc64; animation: gleam .69s ease-out both; }
@keyframes disperse {
  from { opacity: .78; transform: scale(.16); }
  to { opacity: 0; transform: scale(1); }
}
@keyframes gleam {
  from { opacity: 0; transform: scale(.35); }
  25% { opacity: .86; }
  to { opacity: 0; transform: scale(1.65); }
}
</style>
