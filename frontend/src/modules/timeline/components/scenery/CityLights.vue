<script setup lang="ts">
import { useId } from 'vue'

// 选择器缩略图和主画布可同屏，不能共享 SVG 的片段标识。
const windows = 'windows-' + useId()
const blocks = Array.from({ length: 37 }, (_, n) => ({
  x: n * 27,
  width: 23 + n * 11 % 19,
  height: 18 + (n * n * 17 + n * 9) % 61,
}))
</script>

<template>
  <span class="city">
    <span class="afterglow" />
    <span class="orb" />
    <span class="clouds" />
    <svg viewBox="0 0 960 250" class="skyline" preserveAspectRatio="none">
      <defs>
        <pattern :id="windows" width="27" height="21" patternUnits="userSpaceOnUse">
          <path stroke="var(--lamp)" stroke-width="2" d="M2 3h3m6 0h2M19 10h4M7 16h3m7 0h2" />
        </pattern>
      </defs>
      <g opacity=".34" fill="currentColor">
        <rect v-for="block in blocks" :key="block.x" :x="block.x" :width="block.width"
          :height="block.height" :y="188 - block.height" />
        <path d="M174 188V72h5V61h3V49h2V61h4V72h5V188ZM796 188V53l30-8V188Z" />
      </g>
      <g fill="currentColor">
        <path d="M0 188V98h32v19h16v-9h40v46h16v-19h21v-19h12V82h20v69h13v-21h38v-24h27v40h28v-25h30v16h39v17h56v8h40v-8h65v-24h33v37h48v-22h24v-37h21v40h32v-23h24V81h32v39h41V64h23v70h40v-33h46v41h22v-20h29V83h52v105Z" />
        <path stroke="currentColor" stroke-width="2" d="M147 83V55M759 67V38M923 90V62" />
      </g>
      <g :fill="'url(#' + windows + ')'" class="windows">
        <rect v-for="block in blocks" :key="block.x" :x="block.x" :width="block.width - 8"
          :y="188 - block.height" :height="block.height" />
        <path d="M138 87h18v50h-18zM681 85h19v45h-19zM753 69h12v62h-12zM912 88h34v36h-34z" />
      </g>
      <path stroke="var(--lamp)" stroke-width="2" stroke-dasharray="5 12 2 17" d="M0 186H960" />
      <path class="traffic" fill="none" stroke="var(--lamp)" stroke-width="2.5" stroke-dasharray="3 91 4 167" d="M0 181H960" />
    </svg>
    <span class="river">
      <i v-for="n in 24" :key="n" :style="{
        left: (n * 37.37 % 100) + '%', height: (30 + n * 17 % 70) + '%',
        animationDelay: -(n * 1.31 % 5) + 's',
      }" />
    </span>
  </span>
</template>

<style scoped>
.city {
  position: absolute;
  inset: 0;
  --lamp: #fff1d0;
  color: color-mix(in srgb, var(--accent) 32%, #71758a);
  background: linear-gradient(#b8cbe2, #ffdfcd 57%, #fae7d8);
}
:root.dark .city {
  --lamp: #ffda92;
  color: color-mix(in srgb, var(--bg) 64%, #111325);
  background: linear-gradient(var(--bg), color-mix(in srgb, var(--bg) 72%, #c77866) 74%, var(--surface));
}
.afterglow {
  position: absolute;
  inset: 0;
  background: radial-gradient(ellipse 55% 38% at 20% 64%, #ffb66f52, transparent),
    radial-gradient(ellipse 46% 22% at 77% 68%, #e6aed45c, transparent);
}
.orb {
  position: absolute;
  left: 18%;
  top: 15%;
  width: clamp(13px, 5cqw, 40px);
  aspect-ratio: 1;
  border-radius: 50%;
  background: #fff9d7;
  box-shadow: 0 0 40px 14px #fff0c7af;
}
:root.dark .orb {
  width: clamp(9px, 3cqw, 26px);
  background: #fff7ed;
  box-shadow: 0 0 21px 4px #ffddc25e;
}
.clouds {
  position: absolute;
  inset: 0 -10% 50%;
  background: radial-gradient(ellipse 30% 3% at 20% 42%, #ffd3b24f, transparent),
    radial-gradient(ellipse 33% 4% at 22% 45%, #ffc6ae44, transparent),
    radial-gradient(ellipse 40% 3% at 74% 25%, #ffe5da3b, transparent);
}
.animated .clouds { animation: breeze 24s ease-in-out infinite alternate; }
@keyframes breeze { to { transform: translateX(8%); } }
.skyline {
  position: absolute;
  width: calc(100% + 40px);
  height: 80%;
  left: -20px;
  bottom: 4%;
  translate: calc(var(--pan, 0px) * .55) 0;
  transition: translate .42s ease-out;
}
.windows { opacity: .58; }
.animated .windows { animation: evening 9s ease-in-out infinite alternate; }
.animated .traffic { animation: traffic 12s linear infinite; }
.river {
  position: absolute;
  inset: 76% -20px 0;
  background: linear-gradient(currentColor, color-mix(in srgb, var(--bg) 70%, currentColor));
  translate: var(--pan, 0px) 0;
  transition: translate .38s ease-out;
}
.river i {
  position: absolute;
  width: 3%;
  top: 0;
  background: repeating-linear-gradient(transparent 0 6px, var(--lamp) 7px 8px, transparent 9px 13px);
  mask-image: radial-gradient(ellipse 40% 80% at 50% 0%, black, transparent);
  opacity: .4;
  transform-origin: top;
}
.animated .river i { animation: glitter 3.7s ease-in-out infinite alternate; }
@keyframes glitter { to { opacity: .12; transform: scale(.62, .88); } }
@keyframes evening { from { opacity: .37; } to { opacity: .8; } }
@keyframes traffic { to { stroke-dashoffset: -265; } }
@container (aspect-ratio < 1.3) {
  .skyline { width: 175%; left: -37%; height: 64%; bottom: 8%; }
}
</style>
