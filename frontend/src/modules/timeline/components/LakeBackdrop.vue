<script setup lang="ts">
import { computed } from 'vue'
import { seasonalLake } from '../composables/useJourneyPreferences'
import LakeSeason from './scenery/LakeSeason.vue'
import lake from '@/assets/scenes/lake-mist.webp'

const props = defineProps<{
  month?: number
  scene: 'lake' | 'rain' | 'snow'
  animated: boolean
}>()

const season = computed(() => {
  const month = props.month
  if (props.scene !== 'lake' || !seasonalLake.value || !month) return
  if (month < 3 || month === 12) return 'winter'
  if (month < 6) return 'spring'
  return month < 9 ? 'summer' : 'autumn'
})
</script>

<template>
  <span class="landscape" :class="[scene, season, { animated }]" aria-hidden="true">
    <img :src="lake" alt="">
    <span class="haze" />
    <LakeSeason v-if="season" :season="season" :animated="animated" />
    <template v-if="scene === 'lake'">
      <svg class="moon" viewBox="0 0 40 40">
        <path fill="currentColor" d="M30 3A19 19 0 1 1 2 26A21 21 0 0 0 30 3Z"/>
      </svg>
      <span class="reflection">
        <i v-for="n in 14" :key="n" :style="{
          top: (n * 6.3) + '%', left: (23 + n * 17 % 44) + '%',
          width: (10 + n * 13 % 28) + '%', animationDelay: -(n * 1.37) + 's',
        }" />
      </span>
      <svg class="rings" viewBox="0 0 1000 200" preserveAspectRatio="none">
        <ellipse cx="176" cy="72" rx="66" ry="11" />
        <ellipse cx="176" cy="72" rx="52" ry="8" />
        <ellipse cx="754" cy="113" rx="55" ry="9" />
        <ellipse cx="754" cy="113" rx="44" ry="7" />
      </svg>
    </template>
  </span>
</template>

<style scoped>
.landscape {
  --moon-x:78%;
  --mist:color-mix(in srgb,var(--bg-soft) 75%,white);
  --shine:#fff8dc;
  position:absolute;
  inset:0;
  isolation:isolate;
  overflow:hidden;
  container-type:size;
  background:var(--bg-soft);
}
img {
  position:absolute;
  width:100%;
  height:100%;
  object-fit:cover;
  object-position:50% 60%;
  transform: translateX(calc(var(--pan, 0px) * .4)) scale(1.06);
  transition: transform .45s ease-out;
  opacity:.44;
  filter:saturate(.55);
}
/* 仅把远山的明暗叠到当前夜色。雾和雪保留冷白，暖棕下也不会变黄。 */
:root.dark .landscape {
  --mist:color-mix(in srgb,var(--ink-2) 42%,#c6d6ef);
  --shine:color-mix(in srgb,var(--ink) 78%,#ccdfff);
  background:var(--bg);
}
:root.dark img {
  mix-blend-mode:luminosity;
  filter:brightness(.58) contrast(1.16);
  opacity:.8;
}
.landscape::before {
  content: '';
  position: absolute;
  inset: 0;
  opacity: .6;
  transition: background-color 1.3s ease;
}
.spring::before { background-color: #f9c5cf; }
.summer::before { background-color: #85d9be; }
.autumn::before { background-color: #ffb15e; }
.winter::before { background-color: #c2e0ff; }
:root.dark .landscape::before { opacity: .17; }
.landscape::after {
  content:'';
  position:absolute;
  inset:0;
  background:linear-gradient(transparent, var(--veil) 54%, transparent 72%, var(--veil));
  --veil:color-mix(in srgb,var(--surface) 52%,transparent);
}
.landscape:is(.rain,.snow) img { filter:grayscale(.6) blur(5px); opacity:.28; }
:root.dark .landscape:is(.rain,.snow) img { filter:brightness(.58) blur(5px); opacity:.46; }
.rain { --mist:#bfd5eb; }
.landscape.snow { --mist:#eef8ff; }
.snow::after { background:linear-gradient(#d2e5fd1f, var(--veil) 58%, #e6f4ff26); }
.haze {
  position:absolute;
  inset:48% -20% 20%;
  translate: var(--pan, 0px) 0;
  transition: translate .35s ease-out;
  background:radial-gradient(ellipse at 36% 52%,var(--mist),transparent 48%),
    radial-gradient(ellipse at 84% 66%,var(--mist),transparent 32%);
  opacity:.42;
}
:root.dark .haze { opacity:.11; }
.moon {
  position:absolute;
  top:13%;
  left:var(--moon-x);
  transform:translate(-50%,-50%);
  width:clamp(14px,min(4.8cqw,6cqh),35px);
  color:var(--shine);
  filter:drop-shadow(0 0 8px #fff0b66e);
  display:none;
}
:root.dark .moon { display:block; }
.reflection {
  position:absolute;
  top:66%;
  height:29%;
  left:var(--moon-x);
  transform:translateX(-50%);
  width:clamp(70px,14%,205px);
  background:radial-gradient(ellipse 34% 66% at 50% 0%,color-mix(in srgb,var(--shine) 22%,transparent),transparent);
  mask-image:linear-gradient(transparent,#000 20% 60%,transparent);
}
.reflection i {
  position:absolute;
  border-radius:50%;
  height:2px;
  opacity:.4;
  background:linear-gradient(90deg,transparent,var(--shine),transparent);
}
.rings { position:absolute; bottom:0; width:100%; height:30%; fill:none; }
.rings ellipse {
  transform-box:fill-box;
  transform-origin:center;
  stroke:var(--shine);
  vector-effect:non-scaling-stroke;
  opacity:0;
}
.animated .haze { animation:breeze 14s ease-in-out infinite alternate; }
.animated .reflection i { animation:glint 4.2s ease-in-out infinite; }
.animated .rings ellipse { animation:spread 10s ease-out infinite; }
.rings ellipse:nth-child(1) { animation-delay:-1s; }
.rings ellipse:nth-child(2) { animation-delay:-.4s; }
.rings ellipse:nth-child(3) { animation-delay:-6s; }
.rings ellipse:nth-child(4) { animation-delay:-5.4s; }
@keyframes breeze { from { transform:translateX(-8%); } to { transform:translateX(10%); } }
@keyframes glint {
  0%,100% { opacity:.08; transform:translateX(-16%) scaleX(.65); }
  50% { opacity:.9; transform:translateX(16%) scaleX(1.2); }
}
@keyframes spread {
  0% { opacity:0; transform:scale(.04); }
  7% { opacity:.52; }
  48%,100% { opacity:0; transform:scale(1); }
}
</style>
