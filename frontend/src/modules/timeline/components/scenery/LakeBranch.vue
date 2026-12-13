<script setup lang="ts">
import { useId } from 'vue'
import type { LakeMonth } from './lakeCalendar'

defineProps<{ month: LakeMonth; animated: boolean }>()
const id = useId()

// 枝梢坐标与落花、落叶的起点共用 420 × 200 的画幅。
const tips = [
  [24, 62, 24, .9], [61, 83, -25, 1], [87, 115, 10, .74],
  [117, 81, -44, .94], [125, 128, 23, .68], [159, 98, 36, 1],
  [188, 112, -30, .82], [209, 139, 52, .58], [144, 37, -13, .8],
  [201, 24, 35, .7], [233, 54, 14, .95], [255, 89, -22, .76],
  [289, 104, 42, .64], [307, 52, 28, .92], [350, 75, 2, .7],
  [372, 45, -52, .72], [401, 33, -16, .44],
  [38, 96, 78, .6], [97, 51, -56, .72], [159, 62, 30, .47],
  [224, 111, -17, .46], [308, 107, 90, .46], [335, 17, 19, .55],
  [119, 40, 56, .62], [251, 13, -36, .61], [377, 85, 60, .42],
].map(([x, y, angle, scale]) => `translate(${x} ${y}) rotate(${angle}) scale(${scale})`)

const willowSprays = [
  [23, 22, .98], [58, 38, 1.25], [80, 44, .89], [131, 58, 1],
  [171, 62, .67], [207, 57, .83], [252, 48, 1.1], [311, 54, .74], [342, 55, .49],
]
</script>

<template>
  <svg class="bough" viewBox="0 0 420 200" :class="{ swaying: animated }">
    <defs>
      <linearGradient :id="id + '-bark'" x2=".18" y2="1">
        <stop stop-color="#554446" />
        <stop offset=".5" stop-color="#382931" />
        <stop offset="1" stop-color="#836458" />
      </linearGradient>
      <radialGradient :id="id + '-bloom'" cx=".5" cy=".5" r=".54">
        <stop stop-color="#ae4c61" />
        <stop offset=".38" stop-color="#e598a6" />
        <stop offset="1" stop-color="#fff2e8" />
      </radialGradient>
      <g :id="id + '-flower'">
        <path :fill="`url(#${id}-bloom)`" d="M0 -1 Q-9 -10 -2 -13 L0 -11 Q5 -16 6 -9 L4 -3 Q14 -10 13 -3 L11 -2 Q16 3 5 4 Q14 12 7 12 L5 11 Q2 15 0 5 Q-6 16 -9 10 L-8 8 Q-15 6 -5 2 Q-16 1 -13 -5 L-11 -5 Q-11 -11 0 -1" />
        <path stroke="#ffdf9d" stroke-width=".9" d="M0 1l-6 -4 M0 1l1 -7 M0 1l6 -1 M0 1l3 5 M0 1l-4 4" />
        <circle r="2" fill="#fff0c3" />
      </g>
      <g :id="id + '-cluster'">
        <use :href="'#' + id + '-flower'" transform="translate(-10 -4) rotate(12) scale(.83 .6)" opacity=".82" />
        <use :href="'#' + id + '-flower'" transform="translate(7 -4) rotate(34) scale(.72)" />
        <use :href="'#' + id + '-flower'" transform="translate(0 9) scale(1 .88)" />
      </g>
      <g :id="id + '-bud'">
        <path d="M-1 2L-9 -8M0 0L4 -13" stroke="#916461" stroke-width="1.4" />
        <path fill="#df8790" d="M-8 -6Q-19 -12 -15 -16 Q-6 -17 -8 -6 M3 -10Q0 -23 8 -22 Q12 -17 3 -10" />
        <path fill="#ffe7ce" d="M3 -12Q3 -21 7 -21Z M-10 -10L-15 -15Q-11 -16 -10 -10" />
      </g>
      <g :id="id + '-leaf'">
        <path fill="currentColor" d="M0 0L-16 6L-13 3L-23 -1L-13 -4L-16 -10L-7 -6L-10 -18L-6 -16L-3 -29L2 -17L6 -20L5 -8L16 -15L13 -8L24 -7L14 0L18 2L4 1L9 9Z" />
        <path fill="#ffe3a4" opacity=".27" d="M0 0L-3 -29L2 -17L6 -20L5 -8Z M0 0L24 -7L14 0Z" />
        <path fill="none" stroke="#ffd29b" stroke-width=".7" opacity=".76" d="M1 6L-2 -21 M-19 -1L0 0L19 -6" />
      </g>
      <g :id="id + '-maple'">
        <use :href="'#' + id + '-leaf'" color="#b45438" transform="translate(-3 -1) rotate(80) scale(.64 .54)" />
        <use :href="'#' + id + '-leaf'" color="#e2a04b" transform="translate(1 1) rotate(198) scale(.76 .94)" />
      </g>
      <g :id="id + '-sprout'">
        <path fill="#809064" d="M1 0Q-5 -17 -21 -17Q-14 -1 1 0 M0 1Q-2 -10 12 -19 Q15 -5 0 1" />
        <path fill="#bed393" d="M0 0Q0 -8 -5 -23Q-14 -11 0 0" />
      </g>
      <g :id="id + '-willow'">
        <path stroke="currentColor" fill="none" stroke-width=".95" d="M0 0C2 51 -24 80 -13 119" />
        <path fill="currentColor" d="M0 5Q-22 25 -18 45 Q-13 26 0 5 M-2 28Q10 44 8 67Q13 45 -2 28
          M-6 45Q-27 67 -26 88Q-22 75 -6 45 M-12 69Q-3 81 -6 104Q-6 83 -12 69 M-15 85Q-23 110 -15 131Q-19 108 -15 85" />
      </g>
    </defs>

    <g class="limb">
      <path :fill="`url(#${id}-bark)`" d="M-25 -33 Q12 6 48 20L85 37Q117 50 151 54Q186 62 226 49L255 45L293 49L326 54Q363 55 412 27Q367 58 329 59L272 52L250 52Q182 70 164 68L117 62L95 56L106 72Q121 93 159 96L187 108L220 113L189 113Q162 101 140 100Q109 98 87 62Q75 48 55 44L9 28L-25 23Z" />
      <path fill="none" stroke="#493539" stroke-width="2.4" stroke-linecap="round" d="M14 20Q38 38 21 68M72 40Q74 77 59 85L39 92M62 82L76 101L89 117
        M95 49L122 38L146 38L164 25M129 96L142 73L168 59Q184 26 214 14L255 11M190 34L184 12
        M158 99L136 113L123 132M178 107L210 140L227 146M201 129L201 149M247 48L265 79L292 106L312 107M263 78L249 97
        M301 53L334 26L335 16M316 56L352 77L382 84M367 48L393 54" />
      <path stroke="#cf9d79" stroke-width="2" opacity=".45" fill="none" d="M0 2Q58 44 126 53L158 61M100 74L124 93L161 99M201 56L249 47L302 51" />
      <g class="detail" :opacity="month.frost ?? 0" fill="#dce5ef" fill-opacity=".82">
        <path d="M-10 5L-9 -9Q13 5 31 12Q36 9 51 18L70 26Q99 38 121 45Q129 43 139 49L176 55Q194 53 206 53L183 60L152 58L115 51Q65 40 -10 5" />
        <path d="M213 53Q240 40 273 45L316 51L337 53Q324 57 292 52L262 49Z M103 72Q117 84 144 89L160 94L175 104L153 97Q119 97 103 72 M335 55Q359 46 396 36Q365 55 335 55" />
        <path opacity=".48" d="M0 4Q53 24 90 44L62 37L42 33L0 14 M128 54L152 55L191 58L152 63Z" />
      </g>
      <g class="detail" :opacity="month.willow ?? 0">
        <g v-for="([x, y, size], i) in willowSprays" :key="x" :transform="`translate(${x} ${y}) scale(${size})`">
          <g :class="{ waving: animated && month.willow }" :style="{ animationDelay: -i * 1.67 + 's' }">
            <use :href="'#' + id + '-willow'" color="#597760" />
            <use :href="'#' + id + '-willow'" color="#94aa62" transform="rotate(-10) scale(.84)" />
            <use :href="'#' + id + '-willow'" color="#c2c880" transform="rotate(12) scale(.72)" />
          </g>
        </g>
      </g>
      <g v-for="(tip, i) in tips" :key="tip" :transform="tip">
        <use class="detail" :href="'#' + id + '-bud'" :opacity="month.buds ?? 0" />
        <use class="detail" :href="'#' + id + '-sprout'" :opacity="(month.willow ?? 0) * .85" />
        <use class="detail" :href="'#' + id + (i % 3 ? '-cluster' : '-flower')" :opacity="month.flowers ?? 0" />
        <use class="detail" :href="'#' + id + (i % 2 ? '-maple' : '-leaf')" :color="i % 4 ? '#e6b350' : '#cd5e35'"
          :opacity="i % 3 || month.fullCanopy ? month.maple ?? 0 : 0" />
      </g>
    </g>
  </svg>
</template>

<style scoped>
.bough {
  position: absolute;
  width: var(--branch-width);
  top: 0;
  left: 0;
  overflow: visible;
  opacity: .85;
}
:root.dark .bough { opacity: .72; }
.swaying {
  translate: var(--pan, 0px) 0;
  transition: translate .45s ease-out;
}
.swaying .limb { animation: sway 7s ease-in-out infinite alternate; }
.swaying .detail { transition: opacity 1.1s ease; }
.waving { animation: willow 4s ease-in-out infinite alternate; }
@keyframes sway { from { transform: rotate(-1deg); } to { transform: rotate(1.5deg); } }
@keyframes willow { from { transform: rotate(-3deg); } to { transform: rotate(7deg); } }
</style>
