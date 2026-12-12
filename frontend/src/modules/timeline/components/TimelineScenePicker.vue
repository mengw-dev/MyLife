<script setup lang="ts">
import { useId } from 'vue'
import { journeyReduced, setTimelineScene, setWeatherMotion, showWeatherMotion, timelineScene, timelineScenes } from '../composables/useJourneyPreferences'
import JourneyScenery from './JourneyScenery.vue'

const group = useId()
</script>

<template>
  <fieldset class="scene-picker" aria-label="时间线场景">
    <label v-for="scene in timelineScenes" :key="scene.value">
      <input type="radio" :name="group" :checked="timelineScene === scene.value"
        @change="setTimelineScene(scene.value)">
      <span class="sample">
        <JourneyScenery :scene="scene.value" level="year" :animated="!journeyReduced && timelineScene === scene.value" />
        <span class="sample-route" aria-hidden="true" />
      </span>
      <span class="scene-caption">
        <span><strong>{{ scene.label }}</strong><small>{{ scene.description }}</small></span>
        <i aria-hidden="true" />
      </span>
    </label>
  </fieldset>
  <div class="motion-option">
    <input :id="group" type="checkbox" :checked="showWeatherMotion" :disabled="journeyReduced"
      @change="setWeatherMotion(!showWeatherMotion)">
    <label :for="group">停在某一天时，在照片上短暂显示日记天气</label>
    <small v-if="journeyReduced">减少动效已开启</small>
  </div>
</template>

<style scoped>
.scene-picker { display:grid; grid-template-columns:repeat(2,minmax(0,1fr)); gap:12px; margin:0; padding:0; border:0; min-width:0; }
.scene-picker label { position:relative; cursor:pointer; display:grid; overflow:hidden; border:1px solid var(--line); border-radius:16px; background:var(--surface); transition:border-color .2s var(--ease),transform .2s var(--ease),box-shadow .2s var(--ease); }
.scene-picker label:hover { border-color:var(--line-strong); transform:translateY(-2px); box-shadow:var(--shadow-panel); }
label:has(:checked) { border-color:var(--accent); box-shadow:0 0 0 2px var(--accent-soft); }
label:has(:focus-visible) { outline:2px solid var(--accent); outline-offset:3px; }
.sample { display:block; position:relative; isolation:isolate; height:84px; overflow:hidden; background:var(--bg); }
.sample-route { position:absolute; width:120%; height:70%; left:-10%; top:8%; border-bottom:1.5px solid color-mix(in srgb,var(--accent) 65%,var(--line-strong)); border-radius:50%; transform:rotate(-5deg); box-shadow:0 4px 10px var(--accent-soft); }
.sample-route::before,.sample-route::after { content:''; position:absolute; bottom:-4px; width:7px; height:7px; border:2px solid var(--surface); border-radius:50%; background:var(--accent); box-shadow:0 0 0 1px var(--accent); }
.sample-route::before { left:29%; }.sample-route::after { right:25%; }
.scene-caption { display:flex; align-items:center; justify-content:space-between; gap:8px; min-height:58px; padding:9px 12px; color:var(--ink-2); }
.scene-caption > span { display:grid; gap:2px; }
.scene-caption strong { color:var(--ink); font:600 13px/1.4 var(--font-sans); }
.scene-caption small { color:var(--muted); font:400 10px/1.4 var(--font-sans); }
input:checked ~ .scene-caption { color:var(--accent-deep); background:var(--accent-soft); }
input:checked ~ .scene-caption i { flex:0 0 auto; width:7px; height:12px; margin-right:3px; border:solid currentColor; border-width:0 2px 2px 0; transform:translateY(-2px) rotate(45deg); }
.scene-picker input { position:absolute; inset:0; z-index:2; width:100%; height:100%; opacity:0; margin:0; cursor:pointer; }
@media (max-width:420px) { .scene-picker { gap:8px; }.sample { height:64px; }.scene-caption { padding:8px 9px; }.scene-caption small { display:none; } }
@media (prefers-reduced-motion:reduce) { label { transition:none; } .scene-picker label:hover { transform:none; } }
.scene-caption { min-height:44px; }
@media(max-width:520px) { .scene-caption small { display:none; } .sample { height:68px; } }
.motion-option { display:flex; gap:8px; align-items:center; margin-top:16px; font:var(--type-meta); color:var(--ink-2); }
.motion-option input { accent-color:var(--accent); }
.motion-option label { cursor:pointer; }
.motion-option small { color:var(--muted); }
</style>
