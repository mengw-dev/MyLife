<script setup lang="ts">
import { useTheme } from '@/shared/composables/useTheme'
import { reducedMotion } from '@/shared/composables/useMotionPreference'
import morning from '../assets/lake-journal-morning.webp'
import dusk from '../assets/lake-journal-dusk.webp'
import night from '../assets/lake-journal-night.webp'

const { isDark } = useTheme()
</script>

<template>
  <div class="landscape" :class="{ night: isDark }" role="img"
    aria-label="远山倒映在湖里，有人坐在木栈桥尽头，低头在摊开的本子上写日记。">
    <div class="painting" aria-hidden="true">
      <img :src="morning" :fetchpriority="isDark ? 'low' : 'high'" alt="">
      <img class="evening" :src="night" :fetchpriority="isDark ? 'high' : 'low'" alt="">
      <img v-if="!reducedMotion" class="sunset" :src="dusk" fetchpriority="low" alt="">
      <div class="sky">
        <span class="sun" />
        <svg viewBox="0 0 40 40" class="moon">
          <path d="M29 2a19 19 0 1 1-27 26A21 21 0 0 0 29 2Z" fill="#fff2c6" />
        </svg>
      </div>
      <svg v-if="!reducedMotion" class="water" viewBox="0 0 1402 1122" fill="none">
        <g class="glints" stroke-linecap="round">
          <path d="M146 556h25m-30 17h12m228 24h25m9 0h5m158-21h26m65 60h39m11 0h24m-66 41h20" />
          <path d="M161 580h20m204-23h16m3 21h32m151 41h22m-15 12h9m133 16h29m-56 15h22m-21 29h35" />
          <path d="M147 613h19m210 15h29m1-29h15m150-47h16m5 51h24m79 13h35m-33 37h19m29 13h15" />
        </g>
        <g class="ripples">
          <ellipse cx="508" cy="672" rx="82" ry="11" />
          <ellipse cx="508" cy="672" rx="67" ry="9" />
          <ellipse cx="817" cy="604" rx="60" ry="8" />
          <ellipse cx="817" cy="604" rx="47" ry="6" />
        </g>
        <g class="fireflies" fill="#ffedaa">
          <circle cx="1230" cy="681" r="3.8" />
          <circle cx="1296" cy="602" r="3" />
          <circle cx="1145" cy="619" r="3.5" />
          <circle cx="1328" cy="703" r="3.8" />
        </g>
      </svg>
    </div>
  </div>
</template>

<style scoped>
/* 单一进度控制天色、落日和月升。切换中途反向时从当前位置折返。 */
@property --journal-night {
  syntax: "<number>";
  inherits: true;
  initial-value: 0;
}
.landscape {
  position:absolute;
  inset:0;
  container-type:size;
  pointer-events:none;
  --journal-night:0;
}
.night { --journal-night:1; }
@media (prefers-reduced-motion:no-preference) {
  :root:not(.reduce-motion) .landscape { transition:--journal-night 2.8s ease-in-out; }
}
/* 三幅画、水纹和天体共用坐标。窄屏优先保留右侧写字的人。 */
.painting {
  position:absolute;
  width:max(100cqw, 125cqh);
  aspect-ratio:5 / 4;
  left:66%;
  top:40%;
  transform:translate(-66%, -40%);
}
.painting img, .sky { position:absolute; inset:0; width:100%; height:100%; }
.evening { opacity:var(--journal-night); }
.sunset {
  /* 只取晚霞与湖上倒影，月亮由天空层绘制。 */
  mask-image:linear-gradient(transparent 14%, black 27% 70%, transparent 93%);
  opacity:min(calc(var(--journal-night) * 1.9), calc((1 - var(--journal-night)) * 1.9));
}
.sky {
  clip-path:polygon(0 0,100% 0,100% 31%,75% 34%,53% 35%,45% 33%,36% 34.5%,24% 34%,14% 32.5%,8% 33%,0 32%);
}
.sun, .moon {
  position:absolute;
  width:clamp(17px, 5.8cqw, 44px);
  aspect-ratio:1;
  /* 容器比画面窄时向中间收，横幅则贴近山脊。 */
  left:calc(max(23%, 58% - 35cqw) + var(--drift) * 8%);
  --peak:max(17%, 40% - 25cqh);
  top:calc(var(--peak) + (39% - var(--peak)) * var(--fall) * var(--fall));
  transform:translate(-50%, -50%);
}
.sun {
  --fall:min(1, var(--journal-night) * 2);
  --drift:var(--fall);
  border-radius:50%;
  background:linear-gradient(#fffef0,#fff1b0);
  box-shadow:0 0 9px #fffac4, 0 0 26px 10px #ffcd7299, 0 0 65px 30px #ffd38361;
  opacity:clamp(0, 4 - var(--fall) * 4, 1);
}
.moon {
  --fall:min(1, (1 - var(--journal-night)) * 2);
  --drift:calc(-1 * var(--fall));
  filter:drop-shadow(0 0 6px #ffedb881) drop-shadow(0 0 18px #ffdf974d);
}
.water {
  position:absolute;
  inset:0;
  width:100%;
  height:100%;
  opacity:var(--lake-motion, 1);
  transition:opacity .55s ease;
}
.glints {
  stroke:#ffedb5;
  stroke-width:3.5;
}
.glints path { animation:shimmer 3.2s ease-in-out infinite; }
.glints path:nth-child(2) { animation-delay:-1.15s; animation-duration:3.7s; }
.glints path:nth-child(3) { animation-delay:-2.3s; }
@keyframes shimmer {
  0%, 100% { opacity:.05; transform:translate(-8px, -2px); }
  48% { opacity:.82; }
  85% { opacity:0; transform:translate(13px, 3px); }
}
.ripples ellipse {
  transform-box:fill-box;
  transform-origin:center;
  vector-effect:non-scaling-stroke;
  stroke:#ffe7b2;
  animation:ring 8.5s ease-out infinite;
}
.ripples ellipse:nth-child(1) { animation-delay:-.95s; }
.ripples ellipse:nth-child(2) { animation-delay:-.4s; }
.ripples ellipse:nth-child(3) { animation-delay:-5.2s; }
.ripples ellipse:nth-child(4) { animation-delay:-4.7s; }
@keyframes ring {
  0% { opacity:0; transform:scale(.06); }
  6% { opacity:.62; }
  46%,100% { opacity:0; transform:scale(1); }
}
.fireflies { opacity:var(--journal-night); }
.fireflies circle {
  filter:drop-shadow(0 0 7px #ffb74d);
  animation:drift 7s ease-in-out infinite alternate;
}
.fireflies circle:nth-child(2) { animation-delay:-3s; animation-duration:8s; }
.fireflies circle:nth-child(3) { animation-delay:-5s; animation-duration:6s; }
.fireflies circle:nth-child(4) { animation-delay:-1.5s; }
@keyframes drift {
  0% { opacity:.12; transform:translate(8px, 8px); }
  31% { opacity:1; transform:translate(-9px, -24px); }
  63% { opacity:.25; transform:translate(-35px, -12px); }
  100% { opacity:.9; transform:translate(-48px, -47px); }
}
</style>
