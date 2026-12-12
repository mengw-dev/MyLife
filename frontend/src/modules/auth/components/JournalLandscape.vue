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
  left:calc(max(23%, 66% - 37cqw) + var(--drift) * 8%);
  --peak:max(17%, 40% - 30cqh);
  top:calc(var(--peak) + (39% - var(--peak)) * var(--fall) * var(--fall));
  transform:translate(-50%, -50%);
}
.sun {
  --fall:min(1, var(--journal-night) * 2);
  --drift:var(--fall);
  border-radius:50%;
  background:linear-gradient(#fffef0,#fff1b0);
  box-shadow:0 0 9px #fffac4, 0 0 26px 10px #ffcd7299, 0 0 65px 30px #ffd38361;
  opacity:clamp(0, 1.4 - var(--fall) * 1.4, 1);
}
.moon {
  --fall:min(1, (1 - var(--journal-night)) * 2);
  --drift:calc(-1 * var(--fall));
  filter:drop-shadow(0 0 6px #ffedb881) drop-shadow(0 0 18px #ffdf974d);
}
</style>
