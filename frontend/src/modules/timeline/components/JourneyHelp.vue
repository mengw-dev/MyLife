<script setup lang="ts">
import type { useJourneyCamera } from '../composables/useJourneyCamera'
defineProps<{ camera: ReturnType<typeof useJourneyCamera> }>()
</script>
<template>
  <details><summary>如何浏览时间线</summary>
    <p>滚轮走近或拉远，按住左键左右拖动。点击年份、月份或对应照片逐层展开，点击日期查看当天记录；刻度旁的年月标签可以打开该时段概览。</p>
    <p>键盘：聚焦时间线后用 ← → 移动，+ / − 缩放。Ctrl / ⌘ + 滚轮保留浏览器缩放。</p>
    <fieldset><legend>辅助导航</legend><div><button class="quiet-button" @click="camera.zoomByFactor(1.8)">放大</button><button class="quiet-button" @click="camera.zoomByFactor(1/1.8)">缩小</button><button class="quiet-button" @click="camera.panByPixels(-300)">向前</button><button class="quiet-button" @click="camera.panByPixels(300)">向后</button></div></fieldset>
  </details>
</template>
<style scoped>
summary { cursor:pointer; color:var(--ink-2); padding-block:6px; font-size:13px; }
details[open] summary { margin-bottom:8px; }
p { font-size:12px; color:var(--muted); line-height:1.9; margin:0 0 12px; }fieldset { border:0; padding:0; margin:18px 0 0; }legend { margin-bottom:10px; font-size:12px; color:var(--muted); }fieldset div { display:flex; flex-wrap:wrap; gap:6px; }
</style>
