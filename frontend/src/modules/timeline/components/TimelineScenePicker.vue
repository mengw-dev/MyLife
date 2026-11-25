<script setup lang="ts">
import { useId } from 'vue'
import { setTimelineScene, timelineScene } from '../composables/useJourneyPreferences'
import '../scene.css'

const group = useId()
const scenes = [{ value: 'plain', label: '简洁' }, { value: 'lake', label: '湖畔' }] as const
</script>

<template>
  <fieldset class="scene-picker" aria-label="时间线场景">
    <label v-for="scene in scenes" :key="scene.value">
      <span class="sample" :class="{ 'lake-art': scene.value === 'lake' }" aria-hidden="true"></span>
      <span><input type="radio" :name="group" :checked="timelineScene === scene.value"
        @change="setTimelineScene(scene.value)">{{ scene.label }}</span>
    </label>
  </fieldset>
</template>

<style scoped>
.scene-picker { display:grid; grid-template-columns:repeat(2,minmax(0,1fr)); gap:8px; margin:0; padding:0; border:0; min-width:0; }
label { cursor:pointer; display:grid; gap:7px; padding:5px 5px 8px; border:1px solid var(--line); border-radius:10px; }
label:has(:checked) { background:var(--accent-soft); border-color:var(--accent); }
label:focus-within { outline:2px solid var(--accent); outline-offset:2px; }
.sample { display:block; position:relative; height:48px; border-radius:6px; overflow:hidden; background-color:var(--bg); }
.sample::after { content:''; position:absolute; width:120%; height:60%; left:-10%; top:2%; border-bottom:1px solid var(--line-strong); border-radius:50%; transform:rotate(-4deg); }
label > span:last-child { display:flex; justify-content:center; align-items:center; gap:6px; font:var(--type-meta); color:var(--ink); }
input { margin:0; accent-color:var(--accent-deep); }
</style>
