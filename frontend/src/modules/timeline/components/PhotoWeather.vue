<script setup lang="ts">
import { computed } from 'vue'
import type { WeatherCode } from '@/shared/types/weather'
import { precipitationIntensity } from '../composables/useJourneyPreferences'

const props = defineProps<{ code: WeatherCode; day: number; focus: number }>()
const strength = computed(() => ({ soft: .66, medium: .88, strong: 1 })[precipitationIntensity.value])
const rain = computed(() => props.code.endsWith('RAIN') || props.code === 'THUNDERSTORM')
const snow = computed(() => props.code.endsWith('SNOW'))
</script>

<template>
  <span class="weather-glass" aria-hidden="true"
    :class="[code.toLowerCase(), { rain, snow, heavy: code.startsWith('HEAVY') || code === 'THUNDERSTORM' }]"
    :style="{ '--drift': -Math.abs(day * 1.731 % 11) + 's', opacity: (.5 + focus / 2) * (rain || snow ? strength : 1) }" />
</template>

<style scoped>
/* 每幅小图最多两层纹理，只移动合成层，不为每滴雨建立动画节点。 */
.weather-glass {
  position:absolute;
  inset:0;
  overflow:hidden;
  border-radius:inherit;
  pointer-events:none;
}
.weather-glass::before {
  content:'';
  position:absolute;
  inset:-22%;
  animation:breeze 6s ease-in-out var(--drift) infinite alternate;
}
.sunny::before {
  background:radial-gradient(ellipse at 27% 14%, #ffe5a9a6, transparent 55%),
    linear-gradient(119deg, transparent 27%, #ffeabd42 32%, transparent 39%);
}
.cloudy::before, .overcast::before {
  background:radial-gradient(ellipse 53% 30% at 36% 36%, #22345377, transparent),
    radial-gradient(ellipse 49% 44% at 80% 72%, #fff7e14a, transparent);
}
.overcast { background:#3943532e; }
.fog::before { background:linear-gradient(167deg, transparent 4%, #ece9eb99 42%, transparent 78%); }
.windy::before {
  background:repeating-radial-gradient(ellipse 78% 31% at 20% 140%, transparent 94%, #faffff52 96%, transparent 97%);
  animation-duration:2.8s;
}
.rainbow::before {
  background:radial-gradient(ellipse at 61% 80%, transparent 42%, #ab8bed60 44%, #88cae558 46%,
    #9ae5be55 48%, #ffdf905f 50%, #ff97885c 52%, transparent 54%);
}
@keyframes breeze {
  from { transform:translate(-11%, -3%); opacity:.55; }
  to { transform:translate(12%, 8%); opacity:1; }
}
.rain, .snow { background:linear-gradient(#1a35523d, transparent); }
.rain::before, .snow::before, .heavy::after {
  content:'';
  position:absolute;
  inset:-64px -30px;
  background-size:46px 56px;
  animation:fall 1s linear var(--drift) infinite;
}
.rain::before, .rain::after {
  background-image:radial-gradient(ellipse 1px 6px at 9px 13px, #ffffffe8, transparent),
    radial-gradient(ellipse 1px 4px at 28px 26px, #dfedffe6, transparent),
    radial-gradient(ellipse 1px 5px at 17px 48px, #fff, transparent),
    radial-gradient(ellipse 1px 6px at 40px 39px, #e3edffcb, transparent);
  transform:skewX(-10deg);
  animation-duration:.68s;
}
.heavy_rain::before, .thunderstorm::before { animation-duration:.43s; }
.thunderstorm { background:linear-gradient(#1930536e, #4c6e9117); }
.snow::before, .snow::after {
  background-image:radial-gradient(circle at 14px 9px, white 1px, transparent 2px),
    radial-gradient(circle at 31px 35px, #ffffffe0 1.4px, transparent 2.4px),
    radial-gradient(circle at 8px 44px, #fff 1px, transparent 1.7px),
    radial-gradient(circle at 37px 14px, #fffd .8px, transparent 1.5px);
  animation:drift 3.1s linear var(--drift) infinite;
}
.heavy::after { left:-11px; top:-43px; opacity:.77; animation-duration:.86s; }
.light_snow::before { background-size:57px 56px; opacity:.86; }
.heavy_snow::after { animation-duration:2.27s; scale:1.25; }
.in-transit.heavy::after { display:none; }
@keyframes fall { from { translate:0 -56px; } to { translate:0 0; } }
@keyframes drift { from { translate:0 -56px; } 50% { translate:4px -28px; } to { translate:0 0; } }
</style>
