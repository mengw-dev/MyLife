<script setup lang="ts">
import { journeyReduced, sceneMotionActive, setSceneMotion } from '../../composables/useJourneyPreferences'
</script>

<template>
  <button type="button" role="switch" aria-label="动态背景" class="scene-motion"
    :aria-checked="sceneMotionActive" :disabled="journeyReduced"
    :title="journeyReduced ? '已开启减少动效，背景保持静止' : undefined"
    @click="setSceneMotion(!sceneMotionActive)">
    <span>动态背景<small v-if="journeyReduced">已减少动效</small></span>
    <i aria-hidden="true" />
  </button>
</template>

<style scoped>
.scene-motion {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 10px;
  width: 100%;
  min-height: 44px;
  padding: 0;
  background: none;
  border: 0;
  border-radius: 8px;
  color: var(--ink-2);
  font: 550 14px/1.4 var(--font-sans);
  text-align: start;
}
.scene-motion:enabled:hover { color: var(--accent-deep); }
.scene-motion:disabled { color: var(--muted); cursor: default; }
small { display: block; font-size: 11px; font-weight: 400; }
i {
  box-sizing: border-box;
  width: 34px;
  padding: 3px;
  border-radius: 14px;
  background: var(--muted);
}
i::before {
  content: '';
  display: block;
  width: 14px;
  height: 14px;
  border-radius: 50%;
  background: var(--surface);
}
[aria-checked=true] i { background: var(--accent); }
[aria-checked=true] i::before { transform: translateX(14px); }
@media (forced-colors: active) {
  i { outline: 1px solid ButtonText; }
  i::before { background: ButtonText; }
}
</style>
