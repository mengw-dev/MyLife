<script setup lang="ts">
defineProps<{ snow: boolean; animated: boolean; miniature?: boolean }>()
</script>

<template>
  <span class="window-weather" aria-hidden="true" :class="{ snow, animated, miniature }">
    <i v-for="n in (miniature ? 9 : 38)" :key="n" :style="{
      left: (n * 37.37 % 99) + '%', top: (n * 61.81 % 100) + '%',
      animationDelay: -(n * 1.729 % 9) + 's', animationDuration: (snow ? 7 + n % 7 : 3 + n % 5) + 's',
    }" />
  </span>
</template>

<style scoped>
.window-weather { position:absolute; inset:0; overflow:hidden; pointer-events:none; container-type:size; }
i {
  position:absolute; width:2px; height:clamp(5px,3cqh,18px); border-radius:50%;
  background:linear-gradient(transparent,white); box-shadow:1px 1px 2px #3a395644; opacity:.5;
}
.snow i { width:4px; height:4px; background:white; }
i:nth-child(3n) { filter:blur(1px); scale:1.5; opacity:.7; }
i:nth-child(4n) { scale:.65; opacity:.36; }
.miniature i { width:1px; height:7px; }
.miniature.snow i { width:3px; height:3px; }
@media(prefers-reduced-motion:no-preference) {
  :root:not(.reduce-motion) .animated i { top:-20px !important; animation:trickle linear infinite; }
  :root:not(.reduce-motion) .animated.snow i { animation-name:drift; }
}
@keyframes trickle {
  0% { transform:translateY(0); }
  28% { transform:translateY(33cqh); }
  41% { transform:translateY(35cqh); }
  100% { transform:translateY(calc(100cqh + 40px)); }
}
@keyframes drift {
  from { transform:translate(0,0); }
  45% { transform:translate(2cqw,48cqh); }
  to { transform:translate(-3cqw,calc(100cqh + 40px)); }
}
</style>
