<script setup lang="ts">
defineProps<{
  season: 'spring' | 'summer' | 'autumn' | 'winter'
  animated: boolean
}>()
</script>

<template>
  <span class="season" :class="season">
    <span class="light" />
    <!-- 只在岸边点缀花瓣、萤光、落叶或霜光，留出中间的时间刻度。 -->
    <template v-if="animated">
      <i v-for="n in 12" :key="n" :style="{
        left: ((n % 2 ? 1 : 78) + n * 13.4 % 21) + '%',
        '--height': (n * 29 % 86) + '%',
        animationDelay: -(n * 2.13 % 11) + 's',
        animationDuration: (8 + n % 6) + 's',
      }" />
    </template>
  </span>
</template>

<style scoped>
.season, .light { position: absolute; inset: 0; }
.light {
  mask-image: linear-gradient(90deg, black, transparent 44%, transparent 63%, black);
  opacity: .55;
  transition: background-color 1.3s ease;
}
.spring .light { background-color: #ffbfce6b; }
.summer .light { background-color: #55b79d6b; }
.autumn .light { background-color: #ff9f4c91; }
.winter .light { background-color: #e6f6ffad; }
:root.dark .light { opacity: .25; }
i {
  position: absolute;
  top: var(--height);
  width: 4px;
  height: 4px;
  opacity: 0;
  background: #fffbbe;
  border-radius: 50%;
  box-shadow: 0 0 9px #ffc778;
  animation: gleam ease-in-out infinite;
}
.spring i, .autumn i {
  top: -16px;
  width: 11px;
  height: 7px;
  border-radius: 80% 12% 74% 20%;
  background: linear-gradient(35deg, #f89ead, #fff1eb);
  box-shadow: none;
  animation-name: falling;
  animation-timing-function: linear;
}
.autumn i {
  width: 13px;
  background: linear-gradient(32deg, #b96327, #ecaf45 50%, #ffdc86 51%, #d16c33);
}
.winter i { background: white; box-shadow: 0 0 7px #e4faff; }
i:nth-of-type(even) { --wind: -1; }
@keyframes falling {
  0% { transform: translate(0, 0) rotate(0); opacity: 0; }
  18% { opacity: .86; }
  27% { transform: translate(calc(24px * var(--wind, 1)), 26cqh) rotate(96deg) rotateX(65deg); }
  58% { transform: translate(calc(-15px * var(--wind, 1)), 63cqh) rotate(195deg); }
  88% { opacity: .38; }
  100% { transform: translate(14px, 108cqh) rotate(340deg) rotateX(50deg); opacity: 0; }
}
@keyframes gleam {
  0%, 100% { opacity: 0; }
  35% { opacity: .95; transform: translate(9px,-8px); }
  68% { opacity: .25; transform: translate(-12px,-17px); }
}
@container (max-width: 540px) {
  i:nth-child(3n) { display: none; }
}
</style>
