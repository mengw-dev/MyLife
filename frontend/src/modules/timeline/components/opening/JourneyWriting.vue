<script setup lang="ts">
import { onBeforeUnmount, onMounted, ref, shallowRef } from 'vue'
import FountainPen from '@/modules/yearbook/components/opening/FountainPen.vue'
import {
  createStroke, landingMs, lowerPen, raisedPen, washMs, writePen, type Point, type Sheet,
} from '@/modules/yearbook/components/opening/penMotion'
import { createInkTiming, paintWash } from './watercolor'

const props = defineProps<{
  sheet: Sheet
  node: Point
  routeY: (x: number) => number
  start: number
  end: number
  hillside: boolean
}>()
const emit = defineEmits<{ contact: []; finish: [] }>()
const paper = ref<HTMLCanvasElement>()
const pose = shallowRef(raisedPen(props.sheet))
let frame = 0
let records: HTMLElement[] = []

onMounted(() => {
  const canvas = paper.value!
  const { sheet, node, start, end, routeY } = props
  const stroke = createStroke(sheet, node, start, end, routeY)
  const timing = createInkTiming(sheet, stroke, props.hillside)
  const paint = paintWash(canvas, sheet, timing, stroke)
  if (!paint) return emit('finish')

  // 只读一次布局。让照片在自己所在的纸面浸开后显现，不为动画请求图片。
  const viewport = canvas.parentElement!
  const bounds = viewport.getBoundingClientRect()
  records = Array.from(viewport.querySelectorAll<HTMLElement>('.node-memory,.kind-marks,.journey-label,.period-heading'))
  const delays = records.map(record => {
    const box = record.getBoundingClientRect()
    return timing((box.left + box.width / 2 - bounds.left) / sheet.width,
      (box.top + box.height / 2 - bounds.top) / sheet.height)
  })
  records.forEach((record, i) => record.style.setProperty('--ink-at', Math.min(delays[i], washMs - 460) + 'ms'))

  let contact = false
  const began = performance.now()
  const draw = (now: number) => {
    const elapsed = now - began - landingMs
    if (elapsed >= washMs) return emit('finish')
    if (elapsed < 0) {
      pose.value = lowerPen(sheet, node, 1 + elapsed / landingMs)
    } else {
      if (!contact) {
        contact = true
        emit('contact')
      }
      pose.value = writePen(sheet, stroke, elapsed)
      paint(elapsed)
    }
    frame = requestAnimationFrame(draw)
  }
  frame = requestAnimationFrame(draw)
})

onBeforeUnmount(() => {
  cancelAnimationFrame(frame)
  records.forEach(record => record.style.removeProperty('--ink-at'))
})
</script>

<template>
  <canvas ref="paper" class="ink-paper" aria-hidden="true" />
  <FountainPen :pose="pose" />
</template>

<style scoped>
.ink-paper { position:absolute; inset:0; width:100%; height:100%; z-index:1; pointer-events:none }
</style>
