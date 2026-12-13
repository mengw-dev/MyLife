<script setup lang="ts">
import { computed } from 'vue'
import { precipitationIntensity } from '../composables/useJourneyPreferences'

const props = defineProps<{ snow: boolean; animated: boolean; miniature?: boolean; heavy?: boolean }>()
const count = computed(() => {
  const density = { soft: .62, medium: 1, strong: 1.55 }[precipitationIntensity.value]
  const base = props.miniature ? 16 : props.snow ? 50 : 64
  return Math.round(base * density * (props.heavy ? 1.5 : 1))
})

function duration(n: number) {
  if (props.snow) return props.miniature ? 2.6 + n % 4 * .5 : 6 + n % 7
  if (props.miniature) return (props.heavy ? .65 : 1.05) + n % 5 * .16
  if (props.heavy) return .95 + n % 6 * .16
  return 2.2 + n % 6 * .55
}
</script>

<template>
  <span class="window-weather" aria-hidden="true" :class="[precipitationIntensity, { snow, animated, miniature, heavy }]">
    <i v-for="n in count" :key="n" :style="{
      left: (n * 37.37 % 99) + '%', top: ((n * n * 3.17 + n * 43.75) % 100) + '%',
      animationDelay: -(n * 1.729 % 9) + 's', animationDuration: duration(n) + 's',
    }" />
  </span>
</template>

<style scoped>
.window-weather {
  position:absolute; inset:0; overflow:hidden; pointer-events:none; container-type:size;
  --drop:#fff; --shadow:#48546673; --strength:.78;
}
:root.dark .window-weather { --shadow:#12182780; }
:root:not(.dark) .window-weather:not(.miniature,.snow) {
  --drop:#63758c;
  --shadow:#ffffffcf;
}
:root:not(.dark) .snow:not(.miniature) i { box-shadow:0 1px 3px #475e7c96; }
.window-weather.soft { --strength:.5; }
.window-weather.strong { --strength:1; }
i {
  position:absolute;
  width:2px;
  height:clamp(7px,3.6cqh,23px);
  border-radius:50%;
  background:linear-gradient(transparent,var(--drop));
  box-shadow:1px 1px 2px var(--shadow);
  opacity:var(--strength);
}
.snow i { width:4px; height:4px; background:var(--drop); }
i:nth-child(3n) { filter:blur(.8px); scale:1.4; }
i:nth-child(4n) { scale:.7; opacity:calc(var(--strength) * .68); }
.miniature { --shadow:#112139ad; background:linear-gradient(#16284835,transparent 85%); }
.miniature i { width:1.75px; height:11px; box-shadow:1px 1px 2px #15233bd1; }
.miniature.heavy i { height:14px; }
.miniature.snow i { width:3px; height:3px; }
@container (max-width:480px) {
  .window-weather:not(.miniature) i:nth-child(3n) { display:none; }
  .window-weather:not(.miniature) i:nth-child(5n) { filter:blur(.7px); opacity:.58; }
}
@media(prefers-reduced-motion:no-preference) {
  :root:not(.reduce-motion) .animated i { top:-30px !important; animation:trickle linear infinite; }
  :root:not(.reduce-motion) .animated:is(.miniature, .heavy) i { animation-name:shower; }
  :root:not(.reduce-motion) .animated.snow i { animation-name:drift; }
}
@keyframes trickle {
  0% { transform:translateY(0); }
  28% { transform:translateY(33cqh); }
  41% { transform:translateY(37cqh); }
  100% { transform:translateY(calc(100cqh + 60px)); }
}
@keyframes shower {
  from { transform:translate(7px,0) rotate(8deg); }
  to { transform:translate(-12px,calc(100cqh + 60px)) rotate(8deg); }
}
@keyframes drift {
  from { transform:translate(0,0); }
  45% { transform:translate(2cqw,48cqh); }
  to { transform:translate(-3cqw,calc(100cqh + 60px)); }
}
</style>
