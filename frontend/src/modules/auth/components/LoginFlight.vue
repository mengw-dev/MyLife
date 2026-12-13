<script setup lang="ts">
defineProps<{ night: boolean }>()
</script>

<template>
  <div class="login-flight" aria-hidden="true">
    <template v-if="night">
      <i v-for="index in 3" :key="index" class="firefly" />
    </template>
    <svg v-else class="butterfly" viewBox="-16 -14 32 28" fill="currentColor">
      <g v-for="side in [-1, 1]" :key="side" :transform="'scale(' + side + ' 1)'">
        <g class="wing" stroke="#60436a" stroke-width=".85">
          <path d="M0 2C3-6 15-14 14-7Q14 2 8 3C13 10 3 13 0 3Z" />
          <path d="M1 2L10-5M1 3L7 6" fill="none" opacity=".55" />
          <circle cx="11" cy="-5" r="1.5" fill="#fff3c7" stroke="none" />
        </g>
      </g>
      <path d="M0 7V-3L-2-6M0-3L2-6" fill="none" stroke="#503649" stroke-linecap="round" />
    </svg>
  </div>
</template>

<style scoped>
/* 以两栏之间的空隙为锚点，窄屏沿题图右下角飞出，避开表单。 */
.login-flight {
  position: absolute;
  z-index: 3;
  top: 41%;
  right: calc(430px + min(1.8vw, 28px));
  pointer-events: none;
  transition: opacity .25s ease;
}
:global(.auth-spread:has(input:focus, details[open], .is-error) .login-flight) {
  opacity: 0;
}
.firefly, .butterfly {
  position: absolute;
  opacity: 0;
  animation: flight 23s linear infinite;
}
.butterfly {
  width: 29px;
  height: 26px;
  color: #f5bc68;
  filter: drop-shadow(0 2px 3px #4e2f471f);
}
.wing {
  animation: flutter .31s ease-in-out infinite alternate;
}
.firefly {
  width: 5px;
  height: 5px;
  border-radius: 50%;
  background: #ffefb8;
  box-shadow: 0 0 5px 2px #ffe19d, 0 0 18px 7px #ffbe6066;
}
.firefly:nth-child(2) { top: 52px; left: -13px; animation-delay: .48s; scale: .7; }
.firefly:nth-child(3) { top: -39px; left: -8px; animation-delay: 1.15s; scale: .85; }
@keyframes flutter {
  to { transform: scaleX(.24); }
}
/* 第一帧即出发，一次掠过后长时间留白。 */
@keyframes flight {
  0%  { transform: translate(-140px, 17px) rotate(36deg); opacity: .28; }
  4%  { transform: translate(-89px, -18px) rotate(24deg); opacity: 1; }
  8%  { transform: translate(-52px, -12px) rotate(63deg); opacity: .9; }
  13% { transform: translate(-9px, -37px) rotate(17deg); opacity: 1; }
  17% { transform: translate(-6px, -76px) rotate(-17deg); opacity: .94; }
  22% { transform: translate(-53px, -98px) rotate(-48deg); opacity: .74; }
  26%, 100% { transform: translate(-112px, -110px) rotate(-70deg); opacity: 0; }
}
@media (min-width: 781px) and (max-width: 1040px) {
  .login-flight { right: calc(max(330px, 39vw) + 1.8vw); }
}
@media (max-width: 780px) {
  .login-flight {
    right: 13%;
    top: calc(14px + clamp(155px, max(19svh, 34vw), 220px));
    transform: scale(.78) rotate(-27deg);
  }
}
@media (max-width: 780px) and (max-height: 620px), (prefers-reduced-motion: reduce) {
  .login-flight { display: none; }
}
</style>
