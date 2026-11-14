<script setup lang="ts">
import AppPopover from '@/shared/components/AppPopover.vue'
import type { useJourneyCamera } from '../composables/useJourneyCamera'
defineProps<{ camera: ReturnType<typeof useJourneyCamera> }>()
</script>
<template>
  <AppPopover title="操作帮助" :width="300" class="journey-help">
    <p>滚轮走近或拉远，按住左键左右拖动。点击年份或月份可走近这段时间。</p>
    <p>键盘：聚焦时间线后用 ← → 移动，+ / − 缩放。Ctrl / ⌘ + 滚轮保留浏览器缩放。</p>
    <fieldset><legend>辅助导航</legend><div><button class="quiet-button" @click="camera.zoom(1.8)">放大</button><button class="quiet-button" @click="camera.zoom(1/1.8)">缩小</button><button class="quiet-button" @click="camera.pan(-300)">向前</button><button class="quiet-button" @click="camera.pan(300)">向后</button></div></fieldset>
  </AppPopover>
</template>
<style scoped>
.journey-help :deep(.popover-trigger) { border:0; padding:4px 6px; font-size:11px; min-height:30px; color:var(--muted); }
p { font-size:12px; color:var(--muted); line-height:1.9; margin:0 0 12px; }fieldset { border:0; padding:0; margin:18px 0 0; }legend { margin-bottom:10px; font-size:12px; color:var(--muted); }fieldset div { display:flex; flex-wrap:wrap; gap:6px; }
</style>
