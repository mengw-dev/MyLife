<script setup lang="ts">
import { useId } from 'vue'
import type { PenPose } from './penMotion'

defineProps<{ pose: PenPose }>()
const id = useId()
const paint = (name: string) => 'url(#' + id + name + ')'
</script>

<template>
  <!-- 原点固定在铱粒。旋转、抬笔与缩放均围绕真实笔尖。 -->
  <svg class="fountain-pen" aria-hidden="true" viewBox="0 -22 360 44"
    :style="{
      width: pose.length + 'px', opacity: pose.opacity,
      transform: 'translate3d(' + pose.x + 'px,' + pose.y + 'px,0) translateY(-50%) rotate(' + pose.angle + 'deg)',
      filter: 'drop-shadow(0 ' + (2 + pose.lift * 9) + 'px ' + (1.2 + pose.lift * 5) + 'px #25152955)',
    }">
    <defs>
      <linearGradient :id="id + 'lacquer'" x2="0" y2="1">
        <stop stop-color="#160f23" />
        <stop offset=".12" stop-color="#443452" />
        <stop offset=".25" stop-color="#736080" />
        <stop offset=".36" stop-color="#483359" />
        <stop offset=".64" stop-color="#2c1d40" />
        <stop offset=".91" stop-color="#130e1a" />
        <stop offset="1" stop-color="#4c3546" />
      </linearGradient>
      <linearGradient :id="id + 'brass'" x2=".1" y2="1">
        <stop stop-color="#804922" />
        <stop offset=".2" stop-color="#ffe6a7" />
        <stop offset=".32" stop-color="#fff7cd" />
        <stop offset=".45" stop-color="#c79049" />
        <stop offset=".74" stop-color="#76401d" />
        <stop offset=".91" stop-color="#e4b861" />
        <stop offset="1" stop-color="#673812" />
      </linearGradient>
      <linearGradient :id="id + 'nib'" x2=".37" y2="1">
        <stop stop-color="#885124" />
        <stop offset=".25" stop-color="#e3a647" />
        <stop offset=".48" stop-color="#fff2ba" />
        <stop offset=".68" stop-color="#daab58" />
        <stop offset="1" stop-color="#724221" />
      </linearGradient>
    </defs>
    <path d="M1 0Q12 -3 26 -11L48 -8V8L26 11Q12 3 1 0" :fill="paint('nib')" stroke="#784a28" stroke-width=".8" />
    <path d="M1 0H23M26 -8Q49 0 26 8M18 -4L21 -6M18 4L21 6" fill="none" stroke="#704420" stroke-width="1" />
    <circle cx="23" r="1.75" fill="#382534" />
    <circle cx="1" r="1.15" fill="#714328" />
    <path d="M43 -11Q69 -8 98 -13L294 -12V12L98 13Q69 8 43 11Z" :fill="paint('lacquer')" />
    <path d="M43 -11H48V11H43ZM51 -10H53V10H51ZM92 -13H98V13H92ZM101 -13H103V13H101Z" :fill="paint('brass')" />
    <path d="M107 -8H231" stroke="#dfcedc" opacity=".45" stroke-linecap="round" />
    <text x="156" y="4" fill="#f7d48c" font-family="Georgia,serif" font-size="12" font-style="italic" letter-spacing="1.5">MyLife</text>
    <path d="M239 -15Q328 -16 349 -12Q365 0 349 12Q328 16 239 15Z" :fill="paint('lacquer')" />
    <path d="M239 -15H243V15H239ZM247 -15H254V15H247ZM258 -15H260V15H258ZM339 -14H344V14H339Z" :fill="paint('brass')" />
    <path d="M342 -8L276 -6Q267 -3 276 0L342 -2Z" stroke="#593524" :fill="paint('brass')" />
    <path d="M276 -4L337 -6" stroke="#ffe8a5" />
    <path d="M326 0L328 4L332 5L328 6L326 10L324 6L320 5L324 4Z" fill="#ecc77e" />
  </svg>
</template>

<style scoped>
.fountain-pen {
  position:absolute; top:0; left:0; height:auto; max-width:none; overflow:visible;
  z-index:8; transform-origin:left center; pointer-events:none;
}
</style>
