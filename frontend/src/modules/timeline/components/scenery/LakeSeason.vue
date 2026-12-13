<script setup lang="ts">
import type { LakeMonth } from './lakeCalendar'
import LakeBranch from './LakeBranch.vue'
import LakeShore from './LakeShore.vue'

defineProps<{ month: LakeMonth; animated: boolean }>()

// 从枝梢飘落，落点避开时间线中部。落物与涟漪使用相同的动画周期和落点。
const drift = [
  [188, 112, 86, 10, -3.8], [61, 83, 91, 12, -9.2], [255, 89, 92, 11, -1.1],
  [87, 115, 88, 13, -6], [350, 75, 87, 12, -8], [159, 98, 94, 11, -3],
  [24, 62, 93, 9, -6],
].map(([x, y, water, duration, delay]) => ({
  left: `calc(var(--branch-width) * ${x / 420} + 3cqw)`,
  top: water + '%',
  '--rise': `calc(var(--branch-width) * ${y / 420} - ${water}cqh)`,
  '--cycle': `${duration}s`,
  '--delay': `${delay}s`,
}))
</script>

<template>
  <span class="season" :class="{ moving: animated }">
    <LakeShore :month="month" :animated="animated" />
    <LakeBranch :month="month" :animated="animated" />
    <span class="frost-mist" :class="{ visible: !!month.frost }" :style="{ opacity: month.frost ?? 0 }" />
    <template v-if="animated">
      <Transition name="drift-fade">
        <span v-if="month.leaves || month.petals" :key="month.petals ? 'petal' : 'leaf'"
          :class="month.petals ? 'petals' : 'leaves'">
          <i v-for="n in (month.leaves ?? month.petals)" :key="n" class="drift" :style="drift[n - 1]" />
        </span>
        <span v-else-if="month.fireflies" class="swarm">
          <i v-for="n in month.fireflies" :key="n" class="firefly" :style="{
            left: ((n % 2 ? 1 : 76) + n * 13.4 % 22) + '%',
            top: (48 + n * 17 % 39) + '%',
            animationDelay: -(n * 2.13 % 11) + 's',
            animationDuration: (6 + n % 4) + 's',
          }" />
        </span>
      </Transition>
    </template>
  </span>
</template>

<style scoped>
.season {
  position: absolute;
  inset: 0;
  --branch-width: min(39cqw, 74cqh, 520px);
}
.frost-mist {
  position: absolute;
  inset: 58% -15% 24%;
  background: radial-gradient(ellipse at 42% 50%, #e3efff45, transparent 65%);
}
.moving .frost-mist { transition: opacity 1.1s ease; }
.moving .frost-mist.visible { animation: mist 18s ease-in-out infinite alternate; }
.drift-fade-enter-active, .drift-fade-leave-active { transition: opacity .8s ease; }
.drift-fade-enter-from, .drift-fade-leave-to { opacity: 0; }
.firefly {
  position: absolute;
  width: 4px;
  height: 4px;
  opacity: 0;
  background: #fffbbe;
  border-radius: 50%;
  box-shadow: 0 0 4px #ffbc47, 0 0 10px #ffc778;
  animation: gleam ease-in-out infinite;
}
.drift, .drift::before, .drift::after { position: absolute; }
.drift::before, .drift::after {
  content: '';
  opacity: 0;
  translate: -50% -50%;
  animation: fall var(--cycle) linear var(--delay) infinite;
}
.drift::before {
  width: clamp(8px, 1.2cqw, 14px);
  height: clamp(6px, .8cqw, 10px);
  border-radius: 85% 15% 74% 20%;
  background: linear-gradient(35deg, #da778f, #ffdedf 56%, #fff3e3);
}
.leaves .drift::before {
  width: clamp(13px, 1.5cqw, 19px);
  height: clamp(12px, 1.4cqw, 18px);
  border-radius: 0;
  clip-path: polygon(50% 0, 61% 36%, 83% 22%, 78% 50%, 100% 53%, 66% 76%, 55% 75%, 50% 100%, 45% 75%, 32% 76%, 0 53%, 22% 50%, 17% 22%, 39% 36%);
  background: linear-gradient(90deg, #c96934, #e7a344 48%, #ffde92 51%, #ca5738);
}
.drift::after {
  width: clamp(38px, 6cqw, 82px);
  height: 10px;
  border-radius: 50%;
  border: 1px solid var(--shine);
  animation-name: ripple;
}
@keyframes fall {
  0% { transform: translate(-3cqw, var(--rise)) rotate(-28deg); opacity: 0; }
  6% { opacity: .9; }
  19% { transform: translate(1cqw, calc(var(--rise) * .77)) rotate(72deg) rotateX(52deg); }
  38% { transform: translate(-4cqw, calc(var(--rise) * .49)) rotate(-40deg) rotateX(-48deg); }
  57% { transform: translate(2cqw, calc(var(--rise) * .24)) rotate(108deg) rotateX(60deg); }
  72% { transform: translate(0, 0) rotate(178deg) rotateX(63deg); opacity: .86; }
  95%, 100% { transform: translate(4cqw, 5px) rotate(185deg) rotateX(68deg); opacity: 0; }
}
@keyframes ripple {
  0%, 72% { transform: scale(.05); opacity: 0; }
  75% { opacity: .75; }
  94%, 100% { transform: scale(1); opacity: 0; }
}
@keyframes gleam {
  0%, 100% { opacity: 0; }
  35% { opacity: 1; transform: translate(9px,-8px); }
  68% { opacity: .25; transform: translate(-12px,-17px); }
}
@keyframes mist { to { transform: translateX(12%); } }
@container (max-width: 680px) {
  .season { --branch-width: min(61cqw, 62cqh); }
  .drift:nth-child(3n), .firefly:nth-child(3n) { display: none; }
}
</style>
