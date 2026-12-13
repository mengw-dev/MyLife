<script setup lang="ts">
// 固定坐标使切换日期和缩放时星图保持不动。按亮度分组，只对三层整体做呼吸。
const stars = Array.from({ length: 3 }, (_, layer) =>
  Array.from({ length: 46 }, (_, n) => {
    const index = layer * 46 + n + 1
    const x = (index * 61.8034) % 100
    const y = (index * index * 1.733 + index * 31.8) % 65
    return { left: x + '%', top: y + '%' }
  }))
</script>

<template>
  <span class="starfield">
    <span class="nebula" />
    <span v-for="(points, index) in stars" :key="index" class="stars">
      <i v-for="(point, n) in points" :key="n" :style="point" />
    </span>
    <span class="meteor" />
    <svg class="ridges" viewBox="0 0 960 200" preserveAspectRatio="none">
      <path fill="currentColor" opacity=".29"
        d="M0 48 53 65 124 36 158 45 222 10 246 24 256 22 306 56 360 41 416 63 522 37 570 51 642 27 686 54 759 14 813 52 884 33 960 49V200H0Z" />
      <path fill="white" opacity=".32"
        d="M158 45 222 10 246 24 256 22 306 56 251 34 228 38 211 24 202 39 190 34ZM686 54 759 14 813 52 776 35 767 40 752 24 736 44 728 39Z" />
      <path fill="currentColor" opacity=".42"
        d="M0 30 63 55 87 53 174 87 241 60 308 77 346 66 437 94 536 72 621 86 678 66 740 75 862 46 960 75V200H0Z" />
    </svg>
    <svg class="forest" viewBox="0 0 960 190" preserveAspectRatio="none">
      <path fill="currentColor" d="M0 46Q120 52 225 92T501 130Q735 110 960 45V190H0Z" />
      <path v-for="n in 122" :key="n" fill="currentColor"
        :transform="'translate(' + (n * 8 - 8) + ' ' + (59 + 80 * Math.sin(n / 122 * Math.PI)) + ') scale(1 ' + (.45 + n * 1.73 % 1) + ')'"
        d="M0-34 5-19 3-20 8-10 4-11 10 0H-10L-4-11 -8-10 -3-20 -5-19Z" />
    </svg>
  </span>
</template>

<style scoped>
.starfield {
  position: absolute;
  inset: 0;
  color: color-mix(in srgb, var(--accent) 25%, #505574);
  background: linear-gradient(171deg, #b0c1df, #dfdcea 40%, #ffe4cd 64%, var(--surface));
}
:root.dark .starfield {
  color: color-mix(in srgb, var(--bg) 64%, #0b1026);
  background: linear-gradient(171deg, color-mix(in srgb, var(--bg) 48%, #131c45), var(--bg) 48%,
    color-mix(in srgb, var(--bg) 58%, #b6819a) 68%, var(--surface));
}
.nebula {
  position: absolute;
  inset: -45%;
  mask-image: radial-gradient(ellipse, black 20%, transparent 68%);
  background: radial-gradient(ellipse 8% 55% at 42% 34%, #97c3ff31, transparent),
    radial-gradient(ellipse 16% 57% at 48% 42%, #e9bfff33, transparent);
  transform: rotate(56deg);
}
.stars { position: absolute; inset: 0; opacity: .86; }
.stars i {
  position: absolute;
  border-radius: 50%;
  width: 1px;
  height: 1px;
  background: #fffbe8;
  box-shadow: 0 0 3px #e5eeffb8;
}
.stars i:nth-child(3n) { width: 2px; height: 2px; }
.stars i:nth-child(13n) { box-shadow: 0 0 6px 2px #fff0bc96; }
.stars i:nth-child(13n)::after, .stars i:nth-child(13n)::before {
  content: '';
  position: absolute;
  inset: -4px 0;
  background: linear-gradient(transparent, white, transparent);
}
.stars i:nth-child(13n)::after { rotate: 90deg; }
.animated .stars { animation: twinkle 5s ease-in-out infinite alternate; }
.stars:nth-child(3) { animation-delay: -3s; }
.stars:nth-child(4) { animation-delay: -6s; }
.meteor {
  position: absolute;
  left: 80%;
  top: 6%;
  width: 94px;
  height: 1.5px;
  opacity: 0;
  background: linear-gradient(90deg, white, transparent);
  filter: drop-shadow(0 0 3px #fff7d8);
}
.animated .meteor { animation: shoot 18s linear infinite; }
.ridges, .forest {
  position: absolute;
  inset: auto -20px 0;
  width: calc(100% + 40px);
  height: 45%;
  transition: translate .38s ease-out;
  translate: calc(var(--pan, 0px) * .4) 0;
}
.forest { height: 34%; translate: var(--pan, 0px) 0; }
@container (aspect-ratio < 1.3) {
  .ridges, .forest { width: 164%; left: -32%; }
  .forest { height: 29%; }
}
@keyframes twinkle { from { opacity: .4; } to { opacity: .96; } }
@keyframes shoot {
  0%, 8% { transform: rotate(-24deg) translateX(0); opacity: 0; }
  9.8% { opacity: 1; }
  13%, 100% { transform: rotate(-24deg) translateX(-32cqw); opacity: 0; }
}
</style>
