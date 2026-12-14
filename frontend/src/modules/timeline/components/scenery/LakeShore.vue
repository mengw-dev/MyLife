<script setup lang="ts">
import { useId } from 'vue'
import lake from '@/assets/scenes/lake-mist.webp'
import type { LakeMonth } from './lakeCalendar'

const id = useId()
defineProps<{ month: LakeMonth; animated: boolean }>()
</script>

<template>
  <!-- 对齐 lake-mist 的山脊与岸线，水面和天空不参与染色。 -->
  <svg class="shore" :class="{ moving: animated }" viewBox="0 0 960 362" preserveAspectRatio="none">
    <!-- 借用底图的真实明暗表现雾凇，避免用几何白线描出山脊。 -->
    <defs>
      <linearGradient :id="id + '-frost'" x2="0" y2="1">
        <stop offset=".25" stop-color="white" stop-opacity="0" />
        <stop offset=".36" stop-color="white" />
        <stop offset=".5" stop-color="white" stop-opacity=".56" />
        <stop offset=".59" stop-color="white" stop-opacity="0" />
        <stop offset=".66" stop-color="white" stop-opacity=".82" />
        <stop offset=".69" stop-color="white" stop-opacity="0" />
      </linearGradient>
      <mask :id="id + '-rime'">
        <rect width="960" height="362" :fill="`url(#${id}-frost)`" />
      </mask>
    </defs>
    <g :opacity="month.frost ?? 0" :mask="`url(#${id}-rime)`">
      <image class="snowcap" :href="lake" width="960" height="362" preserveAspectRatio="none" />
    </g>
    <g class="grove" :opacity="month.maple ?? month.willow ?? month.flowers ?? 0"
      :style="{ color: month.maple ? '#c78539' : month.willow ? '#699666' : '#df9cb0' }">
      <path d="M-4 172L32 178L58 193L78 185L106 189L139 214L169 203L186 211L180 231L132 238L93 215L0 206Z
        M248 205L276 204L297 218L324 213L371 234L296 227L242 219Z
        M808 224L849 208L860 182L898 169L911 176L955 145L972 168L951 214L894 224L863 211L840 228Z" />
    </g>
  </svg>
</template>

<style scoped>
/* 与底图相同的 cover 裁切、锚点和视差。原图为 2042 × 770。 */
.shore {
  position: absolute;
  width: max(100%, 100cqh * 2042 / 770);
  height: max(100%, 100cqw * 770 / 2042);
  top: 60%;
  left: 50%;
  translate: -50% -60%;
  transform-origin: 50% calc(60% - 10cqh);
  transform: translateX(calc(var(--pan, 0px) * .4)) scale(1.06);
  transition: transform .45s ease-out;
}
.snowcap { opacity: .68; filter: grayscale(.88) brightness(1.7); }
:root.dark .snowcap { opacity: .25; }
.grove { fill: currentColor; fill-opacity: .23; filter: blur(5px); }
.moving g { transition: opacity 1.1s ease, color 1.1s ease; }
</style>
