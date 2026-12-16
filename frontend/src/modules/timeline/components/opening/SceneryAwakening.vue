<script setup lang="ts">
import { onBeforeUnmount, onMounted, ref } from 'vue'
import type { PaperImpression } from './paperImpression'
import { colourMs, dryMs, smooth, soakMs, wakeMs, type PaperSize } from './starlightTiming'

const props = defineProps<{
  drying: boolean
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
  const { sheet, paper, arrival, drying } = props
  const duration = drying ? dryMs : wakeMs
  const blend = drying ? soakMs : colourMs
  const paperLayer = canvas.value!
  const rect = viewport.getBoundingClientRect()
  const elements = drying ? '.node-memory, .kind-marks, .period-heading, .journey-label, .node-dot' : '.node-memory, .kind-marks'
  records = Array.from(viewport.querySelectorAll<HTMLElement>(elements))
  // 图文与所在区域共用一张时间分布图。合书时先淡去字迹，开卷时等颜色浮现再显字。
  const delays = records.map(record => {
    const box = record.getBoundingClientRect()
    return arrival(box.left - rect.left + box.width * .5, box.top - rect.top + box.height * .48)
  })
  records.forEach((record, i) => {
    const delay = drying ? delays[i] : Math.min(wakeMs - 490, delays[i] + colourMs * .55)
    record.style.setProperty('--wake-at', delay + 'ms')
  })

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
      times[y * width + x] = Math.min(duration - blend, arrival(x * sheet.width / width, y * sheet.height / height))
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
    if (!drying && elapsed <= 0) return
    for (let i = 0; i < times.length; i++) {
      const amount = smooth((elapsed - times[i]) / blend)
      coverage.data[i * 4 + 3] = 255 * (drying ? amount : 1 - amount)
    }
    alpha.putImageData(coverage, 0, 0)
    ctx.globalCompositeOperation = 'destination-in'
    ctx.drawImage(mask, 0, 0, w, h)
  }
  if (!drying) render(0)
  let start: number | undefined
  let paintedAt = -Infinity
  function wake(now: number) {
    start ??= now
    const elapsed = now - start
    if (elapsed >= duration) return emit('finish')
    if (now - paintedAt >= 12) {
      paintedAt = now
      render(elapsed)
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
