<script setup lang="ts">
import { onMounted, ref } from 'vue'
import { separateCanopy } from './canopy'

const props = defineProps<{ source: string }>()
const sky = ref<HTMLCanvasElement>()
const branch = ref<HTMLCanvasElement>()
const ready = ref(false)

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
    ready.value = true
  } catch {
    // 解码失败或浏览器限制像素读取时保留原始静态插画。
  }
})
</script>

<template>
  <span v-show="ready" class="crown">
    <canvas ref="sky" />
    <canvas ref="branch" class="canopy" />
  </span>
</template>

<style scoped>
.crown {
  position: absolute;
  top: 0;
  right: 0;
  width: 72%;
  height: 28%;
}
canvas {
  position: absolute;
  inset: 0;
  width: 100%;
  height: 100%;
}
.canopy {
  transform-origin: 100% 43%;
  transform: rotate(var(--sway, 0deg));
}
</style>
