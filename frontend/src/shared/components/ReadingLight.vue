<script setup lang="ts">
import { computed } from 'vue'
import { useTheme } from '@/shared/composables/useTheme'
import { readingLight } from '@/shared/composables/useReadingLight'

const { isDark } = useTheme()
const light = computed(() => {
  if (readingLight.value === 'auto') return isDark.value ? 'lamp' : 'window'
  return readingLight.value
})
</script>

<template>
  <div v-if="light !== 'off'" class="reading-light" :class="light" aria-hidden="true" />
</template>

<style scoped>
.reading-light {
  position: fixed;
  z-index: -1;
  inset: var(--header-height) 0 0;
  overflow: hidden;
  pointer-events: none;
  mask-image: linear-gradient(90deg, black, transparent min(19vw, 300px), transparent max(81vw, 100% - 300px), black);
  transition: opacity .7s ease;
}
.reading-light::before, .reading-light::after {
  content: '';
  position: absolute;
}
.window::before {
  width: min(550px, 54vw);
  height: 110%;
  top: -23%;
  left: -8%;
  background:
    repeating-linear-gradient(90deg, #986c4126 0 18px, transparent 18px 130px),
    repeating-linear-gradient(0deg, #986c411c 0 16px, transparent 16px 178px),
    #fff1b956;
  transform: skewX(-28deg) rotate(-10deg);
  mask-image: linear-gradient(150deg, black 35%, transparent 75%);
  filter: blur(7px);
}
.window::after {
  right: -100px;
  top: -40px;
  width: 360px;
  height: 540px;
  background:
    radial-gradient(ellipse 13% 5% at 35% 25%, #5c6f4c40, transparent),
    radial-gradient(ellipse 25% 6% at 52% 32%, #5c6f4c36, transparent),
    radial-gradient(ellipse 21% 7% at 38% 55%, #5c6f4c33, transparent),
    radial-gradient(ellipse 40% 15% at 66% 10%, #5c6f4c38, transparent);
  rotate: -32deg;
}
.lamp::before, .lamp::after {
  width: min(66vw, 700px);
  aspect-ratio: 1;
  border-radius: 50%;
  background: radial-gradient(closest-side, #ffbe6a54, #f68a3721 48%, transparent);
}
.lamp::before { right: max(-28vw, -300px); top: -18%; }
.lamp::after { left: max(-30vw, -340px); bottom: -35%; opacity: .6; }
:root.dark .window { opacity: .46; }
@media (prefers-reduced-motion: no-preference) {
  :root:not(.reduce-motion) .reading-light::before { animation: daylight 18s ease-in-out infinite alternate; }
  :root:not(.reduce-motion) .window::after { animation: leaves 10s ease-in-out infinite alternate; }
  :global(body:has(textarea:focus, [contenteditable=true]:focus) .reading-light) { opacity: .24; }
}
@keyframes daylight { to { translate: 24px 20px; opacity: .64; } }
@keyframes leaves { to { translate: -12px 8px; rotate: -26deg; } }
@media (max-width: 680px) {
  .reading-light { mask-image: linear-gradient(black, transparent 180px); }
}
@media (forced-colors: active) { .reading-light { display: none; } }
</style>
