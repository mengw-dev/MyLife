<script setup lang="ts">
import { computed } from 'vue'
import type { WeatherCode } from '@/shared/types/weather'
import { journeyReduced, showPreviewWeather, timelineScene } from '../composables/useJourneyPreferences'
import JourneyScenery from './JourneyScenery.vue'
import WindowWeather from './WindowWeather.vue'

const props = defineProps<{ weather: WeatherCode; month: number }>()
// 复用窗雨、初雪的湖景底图，避免场景的降水与手选天气重叠。
const backdrop = computed(() => {
  const scene = timelineScene.value
  return scene === 'rain' || scene === 'snow' ? 'lake' : scene
})
const snow = computed(() => props.weather.endsWith('_SNOW'))
const rain = computed(() => props.weather.endsWith('_RAIN') || props.weather === 'THUNDERSTORM')
const heavy = computed(() => props.weather.startsWith('HEAVY_') || props.weather === 'THUNDERSTORM')
</script>

<template>
  <JourneyScenery :scene="backdrop" :month="backdrop === 'steps' ? month : undefined" level="day" />
  <span v-if="showPreviewWeather && !journeyReduced"
    class="preview-weather" :class="weather.toLowerCase()" aria-hidden="true">
    <WindowWeather v-if="rain || snow" :snow="snow" :heavy="heavy" animated />
  </span>
</template>

<style scoped>
.preview-weather {
  position:absolute;
  inset:0;
  overflow:hidden;
  pointer-events:none;
  color:color-mix(in srgb, var(--accent) 22%, transparent);
}
.heavy_rain, .thunderstorm { background:linear-gradient(#485d751f, transparent); }
.preview-weather::before {
  content:'';
  position:absolute;
  inset:-12%;
  animation: breeze 10s ease-in-out infinite alternate;
}
.sunny::before {
  background:radial-gradient(ellipse at 22% 12%, #ffd7877a, transparent 53%);
}
.thunderstorm::before {
  background:radial-gradient(ellipse at 66% 0%, #d7e3ff66, transparent 60%);
  animation: distant-light 9s ease-in-out infinite;
}
.rainbow::before {
  background:radial-gradient(ellipse at 50% 80%, transparent 45%, #af94eb55 47%,
    #84c9e755 49%, #8ad8ab55 51%, #ffe48e55 53%, #ff998455 55%, transparent 57%);
}
.cloudy::before, .overcast::before, .fog::before {
  background:radial-gradient(ellipse 48% 25% at 27% 23%, currentColor, transparent),
    radial-gradient(ellipse 45% 24% at 70% 32%, #ffffff40, transparent);
}
.overcast::before { background-color:#66708721; }
.fog::before { background:linear-gradient(172deg, transparent 28%, #eeeaf34f, transparent 73%); }
.windy::before {
  background:repeating-radial-gradient(ellipse 80% 35% at 30% 135%, transparent 96%, currentColor 97%, transparent 98%);
  animation-duration:3s;
}
@keyframes breeze {
  from { transform:translate(-9%, -3%); }
  to { transform:translate(9%, 6%); }
}
@keyframes distant-light {
  0%, 56%, 75%, 100% { opacity:0; }
  63% { opacity:.83; }
}
</style>
