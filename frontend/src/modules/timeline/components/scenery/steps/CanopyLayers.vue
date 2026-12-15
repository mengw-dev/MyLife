<script setup lang="ts">
import { onMounted, ref } from 'vue'
import { canopyLayout, separateCanopy } from './canopy'

const props = defineProps<{ source: string; layout: ReturnType<typeof canopyLayout> }>()
const sky = ref<HTMLCanvasElement>()
const branch = ref<HTMLCanvasElement>()
const state = ref<'pending' | 'ready' | 'fallback'>('pending')

onMounted(async () => {
  const image = new Image()
  image.src = props.source
  try {
    await image.decode()
    if (!sky.value || !branch.value) return
    const width = Math.round(image.naturalWidth * .72)
    const height = Math.round(image.naturalHeight * .28)
    for (const layer of [sky.value, branch.value]) {
      layer.width = width
      layer.height = height
    }
    const backdrop = sky.value.getContext('2d')
    const foreground = branch.value.getContext('2d')
    if (!backdrop || !foreground) return
    foreground.drawImage(image, width - image.naturalWidth, 0)
    const leaves = foreground.getImageData(0, 0, width, height)
    const background = separateCanopy(leaves.data, width, height)
    backdrop.putImageData(new ImageData(background, width, height), 0, 0)
    foreground.putImageData(leaves, 0, 0)
    state.value = 'ready'
  } catch {
    // 解码失败或浏览器限制像素读取时保留原始静态插画。
  } finally {
    if (state.value === 'pending') state.value = 'fallback'
  }
})
</script>

<template>
  <span v-if="state !== 'fallback'" class="crown" :class="{ pending: state === 'pending' }">
    <canvas ref="sky" :data-paper-layer="state === 'ready' ? 'fill' : undefined" />
    <canvas ref="branch" class="canopy" :data-paper-layer="state === 'ready' ? 'fill' : undefined" :style="{
      left: layout.left + 'px', top: layout.top + 'px',
      width: layout.width + 'px', height: layout.height + 'px',
    }" />
  </span>
</template>

<style scoped>
.crown { position: absolute; inset: 0; }
canvas { position: absolute; }
canvas:first-child {
  top: 0;
  right: 0;
  width: 72%;
  height: 28%;
}
.canopy {
  /* 枝条相对视口定位，补色层仍须覆盖原图右上角。 */
  translate: var(--painting-offset) 3cqh;
  transform-origin: 100% 43%;
  transform: rotate(var(--sway, 0deg));
}
</style>
