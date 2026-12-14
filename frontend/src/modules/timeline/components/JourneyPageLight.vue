<script setup lang="ts">
import { onBeforeUnmount, onMounted, ref, useId } from 'vue'

const props = defineProps<{ path: string; origin: number; start: number; end: number }>()
const group = ref<SVGGElement>()
const id = 'page-light-' + useId()
// 光从选中节点出发，只经过当前真实路径。两端留出光尾完全离场的距离。
const rays = [props.start, props.end].map((edge, index) => {
  const direction = index ? 1 : -1
  const trail = direction * Math.min(170, Math.max(80, Math.abs(edge - props.origin) * .36))
  return { id: id + '-' + index, tail: props.origin - trail, distance: edge - props.origin + trail }
})

// 直接按本次唤醒的经过时间平移两束光，不依赖父 SVG 已经运行了多久。
let frame = 0
onMounted(() => {
  const gradients = group.value!.querySelectorAll('linearGradient')
  const start = performance.now()
  function advance(now: number) {
    const progress = Math.max(0, Math.min(1, (now - start) / 1150))
    gradients.forEach((gradient, i) => {
      gradient.setAttribute('gradientTransform', `translate(${rays[i].distance * progress} 0)`)
    })
    if (progress < 1) frame = requestAnimationFrame(advance)
  }
  frame = requestAnimationFrame(advance)
})
onBeforeUnmount(() => cancelAnimationFrame(frame))
</script>

<template>
  <g ref="group" class="page-light">
    <defs>
      <linearGradient v-for="ray in rays" :key="ray.id" :id="ray.id" gradientUnits="userSpaceOnUse"
        :x1="ray.tail" :x2="origin">
        <stop stop-color="#c28033" stop-opacity="0" />
        <stop offset=".63" stop-color="#f4ac42" />
        <stop offset=".85" stop-color="#fff9d2" />
        <stop offset="1" stop-color="#f8cd7e" stop-opacity="0" />
      </linearGradient>
    </defs>
    <g v-for="ray in rays" :key="ray.id" :stroke="'url(#' + ray.id + ')'">
      <path :d="path" stroke-width="13" opacity=".17" />
      <path :d="path" stroke-width="6" opacity=".36" />
      <path :d="path" stroke-width="2.8" />
    </g>
  </g>
</template>
