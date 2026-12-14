<script setup lang="ts">
defineProps<{ night: boolean }>()
</script>

<template>
  <div :key="night ? 'night' : 'day'" class="login-flight" :class="{ night }" aria-hidden="true">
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
  --cycle: 23s;
  --light: #ffc46375;
  --reflected: #d18a374d;
  z-index: 3;
  top: 41%;
  right: calc(430px + min(1.8vw, 28px));
  pointer-events: none;
  transition: opacity .25s ease;
}
@media (max-width: 780px) {
  /* 窄屏题图收起时同步隐藏飞行动画，避免飞到表单上。 */
  :global(.auth-spread:has(details[open], .is-error) .login-flight) { opacity: 0; }
}
.login-flight.night {
  --light: #ffda8052;
  --reflected: #ffcc6d6b;
}
/* 与飞行共用周期。窗光穿过插画边缘，靠近纸页时才出现窄窄的反光。 */
.login-flight::before, .login-flight::after {
  content: '';
  position: absolute;
  pointer-events: none;
  opacity: 0;
}
.login-flight::before {
  inset: -160px auto auto -175px;
  width: 210px;
  height: 265px;
  background: radial-gradient(ellipse, var(--light), transparent 67%);
  animation: spill var(--cycle) ease-in-out infinite;
}
.login-flight::after {
  top: -155px;
  left: calc(min(1.8vw, 28px) - 35px);
  width: 70px;
  height: 200px;
  background: radial-gradient(ellipse, var(--reflected), transparent 70%),
    radial-gradient(ellipse 2px 46% at center, #fff4c7ab, transparent);
  animation: reflection var(--cycle) ease-in-out infinite;
}
@keyframes spill {
  0% { opacity: .2; transform: translate(-65px, 58px) scale(.7); }
  7% { opacity: .8; transform: translate(-12px, 24px); }
  15% { opacity: 1; transform: translate(50px, -22px); }
  23% { opacity: .52; transform: translate(14px, -62px); }
  29%, 100% { opacity: 0; transform: translate(-46px, -78px) scale(.85); }
}
@keyframes reflection {
  0%, 6% { opacity: 0; transform: translateY(48px) scaleY(.5); }
  15% { opacity: 1; transform: translateY(0); }
  24%, 100% { opacity: 0; transform: translateY(-54px) scaleY(.65); }
}
.firefly, .butterfly {
  position: absolute;
  opacity: 0;
  animation: flight var(--cycle) linear infinite;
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
    right: 16%;
    top: calc(32px + clamp(155px, max(19svh, 34vw), 220px));
    transform: scale(.9) rotate(4deg);
  }
  .login-flight::after {
    top: -97px;
    left: -68px;
    rotate: 86deg;
  }
}
@media (max-width: 780px) and (max-height: 620px), (prefers-reduced-motion: reduce) {
  .login-flight { display: none; }
}
</style>
