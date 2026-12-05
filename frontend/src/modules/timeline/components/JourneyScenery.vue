<script setup lang="ts">
import { computed, useId } from 'vue'

const props = withDefaults(defineProps<{
  scene: 'plain' | 'lake' | 'ribbon' | 'fireflies'
  level: 'year' | 'month' | 'day'
  animated?: boolean
}>(), { animated: false })

const gradientPrefix = `journey-${useId()}`
const fireflies = [
  [9, 62, 0], [18, 31, -3], [29, 73, -7], [41, 48, -2], [52, 68, -9],
  [63, 28, -5], [72, 57, -8], [84, 39, -1], [91, 72, -6],
] as const
const sceneryClass = computed(() => [`scene-${props.scene}`, `level-${props.level}`, { animated: props.animated }])
</script>

<template>
  <span class="journey-scenery" :class="sceneryClass" aria-hidden="true">
    <template v-if="scene === 'plain'">
      <span class="paper-orb orb-one" />
      <span class="paper-orb orb-two" />
      <span class="quiet-stars" />
    </template>
    <svg v-else-if="scene === 'lake'" class="lake-landscape" viewBox="0 0 1440 720" preserveAspectRatio="xMidYMid slice">
      <defs>
        <linearGradient :id="`${gradientPrefix}-sky`" x1="0" y1="0" x2="0" y2="1"><stop offset="0" stop-color="var(--scene-sky)" /><stop offset="1" stop-color="var(--scene-horizon)" /></linearGradient>
        <linearGradient :id="`${gradientPrefix}-water`" x1="0" y1="0" x2="0" y2="1"><stop offset="0" stop-color="var(--scene-water-near)" /><stop offset="1" stop-color="var(--scene-water-far)" /></linearGradient>
        <linearGradient :id="`${gradientPrefix}-fade`"><stop offset="0" stop-color="var(--surface)" stop-opacity="0" /><stop offset="1" stop-color="var(--surface)" stop-opacity=".72" /></linearGradient>
      </defs>
      <rect width="1440" height="720" :fill="`url(#${gradientPrefix}-sky)`" />
      <circle class="scene-sun" cx="1120" cy="174" r="50" />
      <path class="mountain-far" d="M0 390 140 300l120 52 170-128 138 98 148-76 162 106 158-132 160 112 164-60 120 92v166H0Z" />
      <path class="mountain-near" d="M0 430 180 348l126 64 178-96 146 90 196-70 168 84 190-68 176 62 160-40 120 56v144H0Z" />
      <rect y="420" width="1440" height="300" :fill="`url(#${gradientPrefix}-water)`" />
      <g class="water-ripples">
        <path d="M80 492c170-24 300 25 472 0s300 24 472 0 260 6 336 0" />
        <path d="M-40 548c190-26 330 28 520 0s330 24 520 0 330 20 480 0" />
        <path d="M120 614c140-18 260 18 400 0s260 18 400 0 260 12 360 0" />
        <path d="M930 462h238M1000 480h160M1030 499h110" />
      </g>
      <path class="near-shore" d="M0 664c230-70 354-30 522 14 206 54 366 22 526-16 164-38 270-34 392-4v62H0Z" />
      <rect y="420" width="1440" height="300" :fill="`url(#${gradientPrefix}-fade)`" />
    </svg>
    <template v-else-if="scene === 'ribbon'">
      <span class="aurora aurora-one" />
      <span class="aurora aurora-two" />
      <span class="aurora aurora-three" />
    </template>
    <template v-else>
      <span class="night-haze" />
      <i v-for="([x, y, delay], index) in fireflies" :key="index" class="scenery-firefly"
        :style="{ left: x + '%', top: y + '%', animationDelay: delay + 's', animationDuration: 9 + index % 4 + 's' }" />
    </template>
  </span>
</template>

<style scoped>
.journey-scenery {
  --scene-sky: #e9eef1;
  --scene-horizon: #f4f0e8;
  --scene-water-near: #b9d2d1;
  --scene-water-far: #e2e7df;
  position: absolute;
  z-index: 0;
  inset: 0;
  overflow: hidden;
  pointer-events: none;
}
:global(:root.dark) .journey-scenery {
  --scene-sky: #201a26;
  --scene-horizon: #332a30;
  --scene-water-near: #2b2732;
  --scene-water-far: #1e1a24;
}
.paper-orb { position: absolute; border-radius: 50%; filter: blur(2px); opacity: .42; }
.orb-one { width: 46vw; height: 46vw; max-width: 620px; max-height: 620px; top: -44%; right: -8%; background: radial-gradient(circle, var(--ambient-1), transparent 68%); }
.orb-two { width: 38vw; height: 38vw; max-width: 520px; max-height: 520px; bottom: -48%; left: -8%; background: radial-gradient(circle, var(--ambient-2), transparent 70%); }
.quiet-stars { position: absolute; inset: 0; opacity: 0; background-image: radial-gradient(1px 1px at 12% 28%, #fff 60%, transparent), radial-gradient(1.4px 1.4px at 32% 72%, #fff 60%, transparent), radial-gradient(1px 1px at 55% 22%, #fff 60%, transparent), radial-gradient(1.3px 1.3px at 76% 66%, #fff 60%, transparent), radial-gradient(1px 1px at 90% 32%, #fff 60%, transparent); background-size: 310px 240px; }
:global(:root.dark) .quiet-stars { opacity: .4; }
.animated .quiet-stars { animation: scenery-twinkle 9s ease-in-out infinite alternate; }
.lake-landscape { width: 100%; height: 100%; opacity: .56; }
.scene-sun { fill: #f3d9aa; opacity: .62; }
:global(:root.dark) .scene-sun { fill: #e8d3ae; opacity: .5; }
.mountain-far { fill: #a9bfc0; opacity: .38; }
.mountain-near { fill: #6f9695; opacity: .28; }
:global(:root.dark) .mountain-far { fill: #3a3344; opacity: .58; }
:global(:root.dark) .mountain-near { fill: #2a2433; opacity: .72; }
.water-ripples { fill: none; stroke: #f7faf4; stroke-width: 2; opacity: .36; }
:global(:root.dark) .water-ripples { stroke: #cfc0ee; opacity: .18; }
.near-shore { fill: #809b8e; opacity: .17; }
.level-month .lake-landscape { opacity: .4; }
.level-day .lake-landscape { opacity: .2; }
.aurora { position: absolute; border-radius: 50%; filter: blur(58px); opacity: .18; transform: translate3d(0, 0, 0); }
.aurora-one { width: 58%; height: 58%; left: -12%; top: -30%; background: #8a78c0; }
.aurora-two { width: 52%; height: 68%; right: -8%; top: 2%; background: #8fbf9f; }
.aurora-three { width: 44%; height: 42%; left: 32%; bottom: -32%; background: #c4a17e; opacity: .1; }
:global(:root.dark) .aurora { opacity: .2; }
.animated .aurora-one { animation: aurora-drift-one 16s ease-in-out infinite alternate; }
.animated .aurora-two { animation: aurora-drift-two 19s ease-in-out infinite alternate; }
.night-haze { position: absolute; inset: 0; background: radial-gradient(ellipse at 55% 100%, color-mix(in srgb, #b9a7e0 12%, transparent), transparent 64%); }
.scenery-firefly { position: absolute; width: 3px; height: 3px; border-radius: 50%; background: #c9a15e; box-shadow: 0 0 8px 2px color-mix(in srgb, #c9a15e 45%, transparent); opacity: .45; }
:global(:root.dark) .scenery-firefly { background: #e8c98a; box-shadow: 0 0 10px 3px #d9b36a66; opacity: .72; }
.animated .scenery-firefly { animation: firefly-wander ease-in-out infinite alternate; }
.level-month .scenery-firefly:nth-of-type(even) { opacity: .18; }
.level-day .scenery-firefly { opacity: .16; }
@keyframes scenery-twinkle { from { opacity: .18; } to { opacity: .48; } }
@keyframes aurora-drift-one { to { transform: translate(12%, 16%) scale(1.08); } }
@keyframes aurora-drift-two { to { transform: translate(-14%, -10%) scale(.94); } }
@keyframes firefly-wander { from { opacity: .14; transform: translate(-7px, 6px); } to { opacity: .74; transform: translate(10px, -12px); } }
@media (max-width: 600px) {
  .lake-landscape { width: 150%; margin-left: -25%; }
  .scenery-firefly:nth-of-type(even) { display: none; }
  .aurora { filter: blur(42px); }
}
@media (forced-colors: active) {
  .journey-scenery { display: none; }
}
</style>
