<script setup lang="ts">
import ReadingMode from '@/modules/yearbook/components/ReadingMode.vue'
import { sections, useReadingModes } from '@/modules/yearbook/readingModes'

const reading = useReadingModes()
</script>

<template>
  <section class="modes" aria-label="阅读模式">
    <div>
      <h3>阅读模式</h3>
      <label><input type="checkbox" :checked="reading.unified" @change="reading.sync(!reading.unified)"> 统一设置</label>
    </div>
    <p>简洁阅读直接显示正文。书页阅读按日期编排，保留页码和装帧。</p>
    <div v-if="reading.unified">
      年鉴、记录库和搜索
      <ReadingMode :model-value="reading.modes.journey" @update:model-value="reading.change('journey', $event)" />
    </div>
    <template v-else>
      <div v-for="(title, key) in sections" :key="key">
        {{ title }}
        <ReadingMode :label="title" :model-value="reading.modes[key]" @update:model-value="reading.change(key, $event)" />
      </div>
    </template>
    <p v-if="!reading.unified">开启统一设置时沿用年鉴模式，之后切换任一处都会同步。</p>
    <div>
      <label><input type="checkbox" :checked="reading.animate" @change="reading.setAnimation(!reading.animate)"> 年鉴开合动画</label>
      <label><input type="checkbox" :checked="reading.animateTurns" @change="reading.setTurnAnimation(!reading.animateTurns)"> 翻页动画</label>
    </div>
    <p>关闭翻页动画后，目录和正文直接切换。简洁模式或开启「减少动效」时自动停用动画。</p>
    <p v-if="reading.storageFailed" role="status">当前浏览器无法保存阅读偏好。</p>
  </section>
</template>

<style scoped>
.modes { padding-block:16px; border-bottom:1px solid var(--line); }
.modes > div { display:flex; align-items:center; justify-content:space-between; gap:8px; flex-wrap:wrap; margin-bottom:8px; }
h3 { margin:0; font-size:16px; }
p { color:var(--muted); font-size:13px; margin:6px 0 12px; line-height:1.6; }
label { cursor:pointer; font-size:14px; }
input { accent-color:var(--accent-deep); vertical-align:middle; }
</style>
