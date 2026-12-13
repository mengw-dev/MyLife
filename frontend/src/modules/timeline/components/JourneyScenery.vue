<script setup lang="ts">
import { computed } from 'vue'
import type { TimelineScene } from '../composables/useJourneyPreferences'
import WindowWeather from './WindowWeather.vue'
import Starfield from './scenery/Starfield.vue'
import CityLights from './scenery/CityLights.vue'
import type { CameraPosition } from '../utils/journeyTime'
import StepsScene from './scenery/steps/StepsScene.vue'
import LakeBackdrop from './LakeBackdrop.vue'

const props = withDefaults(defineProps<{
  scene: TimelineScene
  level: 'year' | 'month' | 'day'
  month?: number
  position?: CameraPosition
  animated?: boolean
}>(), { animated: false })

const fireflies = [
  [6, 58, 0], [11, 34, -3], [16, 70, -7], [22, 44, -2], [27, 62, -9],
  [33, 26, -5], [38, 76, -8], [44, 50, -1], [49, 30, -6], [55, 66, -4],
  [60, 40, -10], [66, 74, -2], [71, 24, -7], [76, 56, -5], [81, 36, -9],
  [86, 68, -3], [91, 46, -6], [95, 60, -1], [14, 52, -8], [30, 40, -4],
  [47, 72, -6], [63, 58, -2], [79, 70, -9], [88, 28, -5],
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
    <template v-else-if="scene === 'lake' || scene === 'rain' || scene === 'snow'">
      <LakeBackdrop :scene="scene" :animated="animated" :month="level === 'year' ? undefined : month" />
      <WindowWeather v-if="scene !== 'lake'" :animated="animated" :snow="scene === 'snow'" />
    </template>
    <StepsScene v-else-if="scene === 'steps'" :month="level === 'year' ? undefined : month"
      :position="position" :animated="animated" />
    <Starfield v-else-if="scene === 'stars'" class="vista" />
    <CityLights v-else-if="scene === 'city'" class="vista" />
    <template v-else-if="scene === 'ribbon'">
      <span class="aurora aurora-one" />
      <span class="aurora aurora-two" />
      <span class="aurora aurora-three" />
      <span class="ribbon-flow" />
    </template>
    <template v-else>
      <span class="night-haze" />
      <i v-for="([x, y, delay], index) in fireflies" :key="index" class="scenery-firefly"
        :style="{ left: x + '%', top: y + '%', animationDelay: delay + 's', animationDuration: 7 + index % 5 + 's' }" />
    </template>
  </span>
</template>

<style scoped>
.journey-scenery {
  position: absolute;
  z-index: 0;
  inset: 0;
  overflow: hidden;
  pointer-events: none;
}
.vista {
  container-type: size;
  isolation: isolate;
  overflow: hidden;
}
.vista::after {
  content: '';
  position: absolute;
  inset: 0;
  background: linear-gradient(transparent 10%, var(--veil) 48%, transparent 72%, var(--veil) 82%, var(--veil));
  --veil: color-mix(in srgb, var(--surface) 54%, transparent);
}
:root:not(.dark) .vista::after { --veil: color-mix(in srgb, var(--surface) 72%, transparent); }
.level-month .vista { opacity: .83; }
.level-day .vista { opacity: .66; }
.paper-orb { position: absolute; border-radius: 50%; filter: blur(2px); opacity: .42; }
.orb-one { width: 46vw; height: 46vw; max-width: 620px; max-height: 620px; top: -44%; right: -8%; background: radial-gradient(circle, var(--ambient-1), transparent 68%); }
.orb-two { width: 38vw; height: 38vw; max-width: 520px; max-height: 520px; bottom: -48%; left: -8%; background: radial-gradient(circle, var(--ambient-2), transparent 70%); }
.animated .orb-one { animation: orb-drift-one 26s ease-in-out infinite alternate; }
.animated .orb-two { animation: orb-drift-two 31s ease-in-out infinite alternate; }
.quiet-stars { position: absolute; inset: 0; opacity: 0; background-image: radial-gradient(1px 1px at 12% 28%, #fff 60%, transparent), radial-gradient(1.4px 1.4px at 32% 72%, #fff 60%, transparent), radial-gradient(1px 1px at 55% 22%, #fff 60%, transparent), radial-gradient(1.3px 1.3px at 76% 66%, #fff 60%, transparent), radial-gradient(1px 1px at 90% 32%, #fff 60%, transparent); background-size: 310px 240px; }
:root.dark .quiet-stars { opacity: .4; }
.animated .quiet-stars { animation: scenery-twinkle 9s ease-in-out infinite alternate; }
/* 阅读密度越高，背景越淡。 */
.level-month :deep(.landscape) { opacity:.83; }
.level-day :deep(.landscape) { opacity:.62; }
.aurora { position: absolute; border-radius: 50%; filter: blur(58px); opacity: .24; transform: translate3d(0, 0, 0); }
.aurora-one { width: 58%; height: 58%; left: -12%; top: -30%; background: #8a78c0; }
.aurora-two { width: 52%; height: 68%; right: -8%; top: 2%; background: #8fbf9f; }
.aurora-three { width: 44%; height: 42%; left: 32%; bottom: -32%; background: #c4a17e; opacity: .14; }
:root.dark .aurora { opacity: .28; }
.animated .aurora-one { animation: aurora-drift-one 16s ease-in-out infinite alternate; }
.animated .aurora-two { animation: aurora-drift-two 19s ease-in-out infinite alternate; }
.ribbon-flow { position: absolute; top: -20%; left: -30%; width: 46%; height: 150%; transform: rotate(14deg); background: linear-gradient(90deg, transparent, color-mix(in srgb, var(--accent) 26%, transparent), transparent); filter: blur(26px); opacity: .5; }
:root.dark .ribbon-flow { opacity: .34; }
.animated .ribbon-flow { animation: ribbon-sheen 13s linear infinite; }
.night-haze { position: absolute; inset: 0; background: radial-gradient(ellipse at 55% 100%, color-mix(in srgb, #b9a7e0 14%, transparent), transparent 64%); }
.scenery-firefly { position: absolute; width: 3.5px; height: 3.5px; border-radius: 50%; background: #d9a94f; box-shadow: 0 0 10px 3px color-mix(in srgb, #d9a94f 55%, transparent); opacity: .6; }
.scenery-firefly:nth-of-type(3n) { width: 4.5px; height: 4.5px; }
:root.dark .scenery-firefly { background: #f0d190; box-shadow: 0 0 12px 4px #d9b36a80; opacity: .85; }
.animated .scenery-firefly { animation: firefly-wander ease-in-out infinite alternate; }
.level-month .scenery-firefly:nth-of-type(even) { opacity: .3; }
.level-day .scenery-firefly { opacity: .24; }
@keyframes scenery-twinkle { from { opacity: .18; } to { opacity: .48; } }
@keyframes orb-drift-one { to { transform: translate(-6%, 8%) scale(1.06); } }
@keyframes orb-drift-two { to { transform: translate(7%, -6%) scale(.96); } }
@keyframes aurora-drift-one { to { transform: translate(12%, 16%) scale(1.08); } }
@keyframes aurora-drift-two { to { transform: translate(-14%, -10%) scale(.94); } }
@keyframes ribbon-sheen { from { transform: rotate(14deg) translateX(-30%); } to { transform: rotate(14deg) translateX(320%); } }
@keyframes firefly-wander { from { opacity: .2; transform: translate(-14px, 10px); } to { opacity: .9; transform: translate(16px, -18px); } }
@media (max-width: 600px) {
  .scenery-firefly:nth-of-type(even) { display: none; }
  .aurora { filter: blur(42px); }
}
@media (forced-colors: active) {
  .journey-scenery { display: none; }
}
</style>
