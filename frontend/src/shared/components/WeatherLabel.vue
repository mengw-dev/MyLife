<script setup lang="ts">
import { weatherLabels, type WeatherCode } from '@/shared/types/weather'
defineProps<{ code: WeatherCode; still?: boolean }>()
</script>

<template>
  <span class="weather" :class="{ still }">
    <svg viewBox="0 0 24 24" aria-hidden="true" fill="none" stroke="currentColor"
      stroke-width="1.6" stroke-linecap="round" stroke-linejoin="round">
      <path v-if="code === 'SUNNY'" d="M17 12a5 5 0 1 1-10 0 5 5 0 1 1 10 0M12 2v2m0 16v2M2 12h2m16 0h2M5 5l1.5 1.5m11 11L19 19M5 19l1.5-1.5m11-11L19 5"/>
      <path v-else-if="code === 'WINDY'" d="M3 8h10a3 3 0 1 0-3-3M2 12h17a2.5 2.5 0 1 0-2.5-2.5M5 16h8a2.5 2.5 0 1 1-2.5 2.5"/>
      <path v-else-if="code === 'RAINBOW'" d="M2 18a10 10 0 0 1 20 0M5 18a7 7 0 0 1 14 0M8 18a4 4 0 0 1 8 0"/>
      <path v-else-if="code === 'FOG'" d="M5 6h12M2 10h20M4 14h15M7 18h14"/>
      <g v-else>
        <path v-if="code === 'CLOUDY'" d="M14 6a4 4 0 1 1 6 5M18 1v1m4 1-1 1M12 3l1 1"/>
        <path d="M6 15a4 4 0 0 1-.4-8 6 6 0 0 1 11.6 1 3.5 3.5 0 1 1 .3 7Z"/>
        <path v-if="code.endsWith('RAIN')" class="drops" d="M8 18l-1 2m9-2-1 2"/>
        <path v-if="code === 'HEAVY_RAIN'" class="drops" d="M12 18l-2 4"/>
        <path v-if="code === 'THUNDERSTORM'" d="M13 13l-3 5h4l-3 5"/>
        <path v-if="code.endsWith('SNOW')" class="drops" d="M8 19v.4m8-.4v.4" stroke-width="3"/>
        <path v-if="code === 'HEAVY_SNOW'" class="drops" d="M12 21v.3" stroke-width="3"/>
      </g>
    </svg>{{ weatherLabels[code] }}
  </span>
</template>

<style scoped>
.weather { display:inline-flex; align-items:center; gap:6px; font:var(--type-meta); color:var(--ink-2); }
svg { width:19px; height:19px; color:var(--warm); }
@media (prefers-reduced-motion:no-preference) {
  :root:not(.reduce-motion) .weather:not(.still) .drops { animation: fall 1.4s ease-out 2; }
}
@keyframes fall { from { transform:translateY(-3px); opacity:0; } 50% { opacity:1; } to { opacity:.3; } }
</style>
