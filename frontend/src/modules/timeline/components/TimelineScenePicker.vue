<script setup lang="ts">
import { useId } from 'vue'
import {
  journeyReduced, precipitationIntensity, precipitationLevels, sceneMotionActive, setPrecipitationIntensity,
  seasonalLake, setSeasonalLake, setTimelineScene, setWeatherMotion, showWeatherMotion, timelineScene, timelineScenes,
} from '../composables/useJourneyPreferences'
import JourneyScenery from './JourneyScenery.vue'

const group = useId()
</script>

<template>
  <fieldset class="scene-picker" aria-label="长卷风景">
    <label v-for="scene in timelineScenes" :key="scene.value" :class="{ panorama: scene.value === 'steps' }">
      <input type="radio" :name="group" :checked="timelineScene === scene.value"
        @change="setTimelineScene(scene.value)">
      <span class="sample">
        <JourneyScenery :scene="scene.value" level="year" :animated="sceneMotionActive && timelineScene === scene.value" />
        <span class="sample-route" aria-hidden="true" />
      </span>
      <span class="scene-caption">
        <span><strong>{{ scene.label }} <span class="print-mode" :class="{ printable: scene.printable }">{{ scene.printable ? '风景入纸' : '直接切换' }}</span></strong><small>{{ scene.description }}</small></span>
        <i aria-hidden="true" />
      </span>
    </label>
  </fieldset>
  <p class="intensity-hint">开启翻页动效后，「风景入纸」仅在开合年鉴时将风景印上纸面。「直接切换」跳过开合年鉴和进出长卷的动画。两种背景下，正文之间都可翻页。</p>
  <div v-if="timelineScene === 'lake'" class="motion-option">
    <input :id="group + '-seasons'" type="checkbox" :checked="seasonalLake" @change="setSeasonalLake(!seasonalLake)">
    <label :for="group + '-seasons'">湖畔随年鉴月份换季，年份总览保留原景</label>
  </div>
  <div class="precipitation">
    <span :id="group + '-intensity'">雨雪强度</span>
    <fieldset :aria-labelledby="group + '-intensity'">
      <label v-for="level in precipitationLevels" :key="level.value">
        <input type="radio" :name="group + '-intensity'" :checked="precipitationIntensity === level.value"
          @change="setPrecipitationIntensity(level.value)">
        <span>{{ level.label }}</span>
      </label>
    </fieldset>
  </div>
  <p class="intensity-hint">用于窗雨、初雪、日记照片与编辑预览中的雨雪。</p>
  <div class="motion-option">
    <input :id="group" type="checkbox" :checked="showWeatherMotion" :disabled="journeyReduced"
      @change="setWeatherMotion(!showWeatherMotion)">
    <label :for="group">让长卷中的照片持续呈现当天的天气</label>
    <small v-if="journeyReduced">减少动效已开启</small>
  </div>
</template>

<style scoped>
.scene-picker { display:grid; grid-template-columns:repeat(2,minmax(0,1fr)); gap:12px; margin:0; padding:0; border:0; min-width:0; }
.scene-picker label { position:relative; cursor:pointer; display:grid; overflow:hidden; border:1px solid var(--line); border-radius:16px; background:var(--sheet); transition:border-color .2s var(--ease),transform .2s var(--ease),box-shadow .2s var(--ease); }
.scene-picker .panorama { grid-column: 1 / -1; }
.panorama .sample { height: clamp(94px, 14vh, 158px); }
.scene-picker label:hover { border-color:var(--line-strong); transform:translateY(-2px); box-shadow:var(--shadow-panel); }
.scene-picker label:has(:checked) { border-color:var(--accent); box-shadow:0 0 0 2px var(--accent-soft); }
label:has(:focus-visible) { outline:2px solid var(--accent); outline-offset:3px; }
.sample { display:block; position:relative; isolation:isolate; height:84px; overflow:hidden; background:var(--bg); }
.sample-route { position:absolute; width:120%; height:70%; left:-10%; top:8%; border-bottom:1.5px solid color-mix(in srgb,var(--accent) 65%,var(--line-strong)); border-radius:50%; transform:rotate(-5deg); box-shadow:0 4px 10px var(--accent-soft); }
.sample-route::before,.sample-route::after { content:''; position:absolute; bottom:-4px; width:7px; height:7px; border:2px solid var(--surface); border-radius:50%; background:var(--accent); box-shadow:0 0 0 1px var(--accent); }
.sample-route::before { left:29%; }.sample-route::after { right:25%; }
.scene-caption { display:flex; align-items:center; justify-content:space-between; gap:8px; min-height:58px; padding:9px 12px; color:var(--ink-2); }
.scene-caption > span { display:grid; gap:2px; }
.print-mode { font:500 11px/1.5 var(--font-sans); color:var(--muted); margin-left:4px; white-space:nowrap; }
.print-mode.printable { color:var(--warm); }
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
.precipitation {
  display:flex; flex-wrap:wrap; align-items:center; justify-content:space-between; gap:8px;
  margin-top:18px; color:var(--ink); font:500 14px/1.5 var(--font-sans);
}
.precipitation fieldset { display:flex; padding:3px; margin:0; border:1px solid var(--line); border-radius:12px; background:var(--bg); }
.precipitation label { position:relative; border-radius:9px; }
.precipitation input { position:absolute; inset:0; margin:0; width:100%; height:100%; opacity:0; cursor:pointer; }
.precipitation label span { display:grid; place-items:center; min-height:36px; min-width:54px; border-radius:inherit; font-size:13px; color:var(--muted); }
.precipitation input:checked + span { color:var(--accent-deep); background:var(--surface-raised); box-shadow:var(--shadow-panel); }
.intensity-hint { margin:6px 0 0; color:var(--muted); font:var(--type-meta); }
.motion-option { flex-wrap:wrap; }
.motion-option label { flex:1; min-width:10em; }
</style>
