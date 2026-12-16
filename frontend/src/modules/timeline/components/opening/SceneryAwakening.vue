<script setup lang="ts">
import { onBeforeUnmount, onMounted, ref } from 'vue'
import type { PaperImpression } from './paperImpression'
import { colourMs, smooth, wakeMs, type PaperSize } from './starlightTiming'

const props = defineProps<{
  reverse?: boolean
  paper?: PaperImpression
  sheet: PaperSize
  viewport: HTMLElement
  arrival: (x: number, y: number) => number
}>()
const emit = defineEmits<{ finish: [] }>()
const canvas = ref<HTMLCanvasElement>()
let frame = 0
let records: HTMLElement[] = []

onMounted(() => {
  const viewport = props.viewport
  const { sheet, paper, arrival } = props
  const paperLayer = canvas.value!
  const rect = viewport.getBoundingClientRect()
  records = Array.from(viewport.querySelectorAll<HTMLElement>('.node-memory, .kind-marks'))
  // 只读一次布局。图像和标题在各自位置显色后才露出。
  const delays = records.map(record => {
    const box = record.getBoundingClientRect()
    return arrival(box.left - rect.left + box.width * .5, box.top - rect.top + box.height * .48)
  })
  records.forEach((record, i) => record.style.setProperty('--wake-at', Math.min(wakeMs - 490, delays[i] + colourMs * .55) + 'ms'))

  const scale = Math.min(1, 300 / Math.max(sheet.width, sheet.height))
  const width = Math.max(1, Math.round(sheet.width * scale))
  const height = Math.max(1, Math.round(sheet.height * scale))
  // 只逐像素更新低分辨率的透明度场，高分辨率纸纤维留在同一张静态画布。
  const mask = document.createElement('canvas')
  mask.width = width
  mask.height = height
  const alpha = mask.getContext('2d')
  const ctx = paperLayer.getContext('2d')
  if (!alpha || !ctx) return emit('finish')
  paperLayer.width = paper?.surface.width ?? width
  paperLayer.height = paper?.surface.height ?? height
  const coverage = alpha.createImageData(width, height)
  const times = new Uint16Array(width * height)
  for (let y = 0; y < height; y++) {
    for (let x = 0; x < width; x++) {
      times[y * width + x] = Math.min(wakeMs - colourMs, arrival(x * sheet.width / width, y * sheet.height / height))
    }
  }
  const { width: w, height: h } = paperLayer
  function render(elapsed: number) {
    if (!ctx || !alpha) return
    ctx.globalCompositeOperation = 'source-over'
    ctx.clearRect(0, 0, w, h)
    if (paper) ctx.drawImage(paper.surface, 0, 0)
    else {
      ctx.fillStyle = '#faf4e5'
      ctx.fillRect(0, 0, w, h)
    }
    if (elapsed <= 0) return
    for (let i = 0; i < times.length; i++) {
      coverage.data[i * 4 + 3] = 255 * (1 - smooth((elapsed - times[i]) / colourMs))
    }
    alpha.putImageData(coverage, 0, 0)
    ctx.globalCompositeOperation = 'destination-in'
    ctx.drawImage(mask, 0, 0, w, h)
  }
  render(props.reverse ? wakeMs : 0)
  let start: number | undefined
  let paintedAt = -Infinity
  function wake(now: number) {
    start ??= now
    const elapsed = (now - start) / (props.reverse ? 780 : wakeMs)
    if (elapsed >= 1) return emit('finish')
    if (now - paintedAt >= 12) {
      paintedAt = now
      render(wakeMs * (props.reverse ? 1 - elapsed : elapsed))
    }
    frame = requestAnimationFrame(wake)
  }
  frame = requestAnimationFrame(wake)
})

onBeforeUnmount(() => {
  cancelAnimationFrame(frame)
  records.forEach(record => record.style.removeProperty('--wake-at'))
})
</script>

<template>
  <canvas ref="canvas" class="awakening-paper" aria-hidden="true" />
</template>

<style scoped>
.awakening-paper { position: absolute; inset: 0; width: 100%; height: 100%; pointer-events: none; }
</style>
