<script setup lang="ts">
import type { useJourneyCamera } from '../composables/useJourneyCamera'
defineProps<{ camera: ReturnType<typeof useJourneyCamera> }>()
</script>
<template>
  <details><summary>浏览帮助</summary>
    <p>滚轮走近或拉远，按住左键左右拖动。点击年、月刻度逐层展开；在日层，点击日期或标题直接读正文，点击星点或照片只将日期移到中间。</p>
    <p>键盘：聚焦岁月长卷后用 ← → 移动，+ / − 缩放。Ctrl / ⌘ + 滚轮保留浏览器缩放。</p>
    <fieldset><legend>辅助导航</legend><div><button class="quiet-button" @click="camera.zoomByFactor(1.8)">放大</button><button class="quiet-button" @click="camera.zoomByFactor(1/1.8)">缩小</button><button class="quiet-button" @click="camera.panByPixels(-300)">向前</button><button class="quiet-button" @click="camera.panByPixels(300)">向后</button></div></fieldset>
  </details>
</template>
<style scoped>
p { font-size:12px; color:var(--muted); line-height:1.9; margin:0 0 12px; }fieldset { border:0; padding:0; margin:18px 0 0; }legend { margin-bottom:10px; font-size:12px; color:var(--muted); }fieldset div { display:flex; flex-wrap:wrap; gap:6px; }
</style>
