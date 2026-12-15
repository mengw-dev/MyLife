<script setup lang="ts">
import { onScopeDispose, ref, watch } from 'vue'
import { useTheme } from '@/shared/composables/useTheme'
import { reducedMotion } from '@/shared/composables/useMotionPreference'
import { useRoute, useRouter } from 'vue-router'
import LoginFlight from './LoginFlight.vue'
import JournalLandscape from './JournalLandscape.vue'
import ThemeSelect from '@/shared/components/ThemeSelect.vue'
import AppBackButton from '@/shared/components/AppBackButton.vue'

defineProps<{ title: string; layout?: 'login'; trialOpen?: boolean }>()
const route = useRoute()
const router = useRouter()
const { isDark, night } = useTheme()
const changingTheme = ref(false)
let themeTimer: ReturnType<typeof setTimeout> | undefined
// 仅换色期间延长过渡，日常输入、聚焦和按钮反馈沿用原速度。
watch([isDark, night], () => {
  if (reducedMotion.value) return
  changingTheme.value = true
  clearTimeout(themeTimer)
  themeTimer = setTimeout(() => { changingTheme.value = false }, 1300)
}, { flush: 'sync' })
onScopeDispose(() => clearTimeout(themeTimer))
const subtitle = '使用之前保存的一次性恢复码重设密码。'
</script>

<template>
  <main class="auth-page" :class="{ 'changing-theme': changingTheme && !reducedMotion }">
    <header class="masthead">
      <div class="masthead-leading">
        <AppBackButton v-if="route.name !== 'login'" fallback="/login" :to="route.name === 'recover-password' ? router.resolve({ path: '/login', query: { redirect: route.query.redirect } }).fullPath : undefined" label="返回登录" />
        <RouterLink to="/" class="wordmark" aria-label="MyLife 首页">
          <svg aria-hidden="true" width="28" height="28" viewBox="0 0 20 20" fill="none" stroke="var(--accent)" stroke-width="1.35" stroke-linejoin="round">
            <path d="M2 4c3-1 5 0 8 2 3-2 5-3 8-2v11c-3-1-5 0-8 2-3-2-5-3-8-2Zm8 2v11"/>
          </svg>
          <span>MyLife</span><small>私人年鉴</small>
        </RouterLink>
      </div>
      <ThemeSelect />
    </header>
    <div class="auth-spread" :class="{ 'auth-spread--login': layout === 'login', 'auth-spread--form': layout !== 'login' }">
      <section class="introduction" aria-labelledby="product-title">
        <JournalLandscape />
        <div class="illustration-caption">
          <span class="volume-label">MY PRIVATE ALMANAC</span>
          <h2 id="product-title">你的私人年鉴</h2>
          <p>把日常、所学与重要时刻，写成可以慢慢回看的人生。</p>
        </div>
      </section>
      <LoginFlight v-if="layout === 'login' && !reducedMotion" :night="isDark" />
      <section class="auth-card">
        <div class="auth-form" :inert="trialOpen">
          <p class="auth-eyebrow">{{ title === '登录' ? '欢迎回来' : title === '创建账号' ? '新的篇章' : '账号帮助' }}</p>
          <h1>{{ title }}</h1>
          <p v-if="title === '找回密码'" class="auth-subtitle">{{ subtitle }}</p>
          <slot />
        </div>
        <slot v-if="trialOpen" name="trial" />
      </section>
    </div>
  </main>
</template>

<style scoped>
.auth-page {
  width: min(1400px, calc(100% - 2 * var(--journey-gutter)));
  margin: auto;
  padding-bottom: 40px;
}
.masthead {
  display: flex;
  align-items: center;
  justify-content: space-between;
  min-height: var(--header-height);
  border-bottom: 1px solid var(--line);
}
.masthead-leading { display: flex; align-items: center; gap: 12px; }
.wordmark { display: inline-flex; align-items: center; gap: 9px; color: var(--ink); font: italic 650 29px/1.2 Georgia, serif; letter-spacing: -.8px; }
.wordmark small { font:500 12px var(--font-sans); color:var(--muted); letter-spacing:.12em; }
.masthead :deep(.popover-trigger) { background: transparent; border-color: var(--line); font-size: 13px; }
.auth-spread {
  position: relative;
  display: grid;
  grid-template-columns: minmax(0, 1fr) minmax(320px, 420px);
  gap: clamp(24px, 3.6vw, 56px);
  align-items: center;
  min-height: calc(100svh - var(--header-height) - 40px);
  padding-block: clamp(16px, 3vh, 40px);
}
.introduction {
  position: relative;
  display: grid;
  grid-template-rows:minmax(0,1fr);
  height: clamp(430px, 65svh, 610px);
  overflow: hidden;
  isolation: isolate;
  border-radius: 24px;
  background: #3e3650;
  box-shadow: var(--shadow-float);
}
.illustration-caption {
  grid-area: 1 / 1;
  align-self: end;
  z-index: 2;
  pointer-events: none;
  padding: 110px clamp(26px, 3.4vw, 48px) clamp(30px, 4vw, 48px);
  color: white;
  background: linear-gradient(transparent, rgb(24 22 44 / 32%) 35%, rgb(20 17 38 / 84%));
}
.volume-label { display: block; margin-bottom: 13px; color: rgb(255 255 255 / 72%); font: 500 10px/1.5 var(--font-sans); letter-spacing: .12em; }
.illustration-caption h2 { margin: 0 0 12px; color: inherit; font: 550 clamp(34px, 3.5vw, 52px)/1.22 var(--font-serif); letter-spacing: -.045em; }
.illustration-caption p { max-width: 31em; margin: 0; color: rgb(255 255 255 / 88%); font: 400 15px/1.85 var(--font-sans); }
.auth-card {
  position: relative;
  display: grid;
  grid-template-columns: minmax(0, 1fr);
  padding: clamp(24px, 3vw, 36px);
  border: 1px solid var(--line);
  border-radius: 24px;
  background: var(--surface);
  box-shadow: var(--shadow-card);
}
/* 两页叠放，登录表单保留高度和输入，切换时不移动卡片或题图。 */
.auth-form, .auth-card :slotted(.trial-entry) { grid-area: 1 / 1; }
.auth-form { display: flex; flex-direction: column; justify-content: center; min-width: 0; }
.auth-form[inert] { visibility: hidden; }
.auth-eyebrow, .auth-card :deep(.trial-eyebrow) { margin-bottom: 12px; color: var(--warm); font: 600 11px/1.5 var(--font-sans); letter-spacing: .18em; }
h1 { margin: 0; font: 600 clamp(32px, 3vw, 40px)/1.25 var(--font-serif); letter-spacing: -.04em; }
.auth-subtitle { margin: 10px 0 20px; color: var(--muted); font: 400 14px/1.75 var(--font-sans); }
.auth-card :deep(.submit-btn) { width: 100%; min-height: 46px; margin-top: 6px; }
.auth-card :deep(.el-input__wrapper) { min-height: 46px; background: var(--bg); }
.auth-card :deep(.el-form-item__label) { margin-bottom: 7px; font-weight: 550; }
.auth-card :deep(.auth-links) { display: flex; justify-content: space-between; flex-wrap: wrap; gap: 4px 24px; margin-top: 18px; color: var(--muted); font-size: 14px; }
.auth-card :deep(.auth-links a) { display: inline-flex; align-items: center; min-height: 32px; }
.auth-card :deep(.auth-links a:hover) { text-decoration: underline; text-underline-offset: 4px; }
:root:not(.reduce-motion) .introduction { animation: ml-rise-in .55s var(--ease-out) both; }
:root:not(.reduce-motion) .auth-card { animation: ml-rise-in .55s var(--ease-out) .12s both; }
@media (min-width: 781px) {
  .auth-spread--login { grid-template-columns: minmax(0, 1fr) minmax(350px, 430px); }
}
@media (max-width: 780px) {
  .auth-spread { display: flex; flex-direction: column; align-items: stretch; gap: 20px; min-height: auto; padding-block: 16px 0; }
  .auth-spread--login .introduction { order: -1; }
  .introduction { height: auto; min-height: 0; max-height: 26svh; aspect-ratio: 16 / 9; border-radius: 24px 24px 56px 24px; }
  .illustration-caption { padding: 48px 24px 20px; }
  .illustration-caption h2 { font-size: 26px; margin-bottom: 6px; }
  .illustration-caption p { font-size: 13px; }

}
/* 极矮手机：表单优先、隐藏插画，保证登录一屏可达；键盘弹出时仍允许自然滚动 */
@media (max-width: 780px) and (max-height: 620px) {
  .introduction { display: none; }
  .auth-spread { padding-block: 12px 0; }
}
/* 注册/找回表单更长：手机隐藏插画保证一屏，桌面保留品牌插画 */
@media (max-width: 780px) {
  .auth-spread--form .introduction { display: none; }
}
@media (max-width: 480px) {
  .auth-page { width: calc(100% - 28px); padding-bottom: 24px; }
  .masthead-leading { gap: 4px; }
  .wordmark { font-size: 24px; }
  .auth-card { padding: 28px 22px; border-radius: 20px; }
  .introduction { min-height: 0; }
  .volume-label { font-size: 9px; }
}
h1 { margin-bottom:22px; }
.auth-spread { max-width:1180px; margin:auto; }
@media(max-width:780px) {
  .auth-spread {
    max-width: 510px;
    --cover-height: min(clamp(155px, max(19svh, 34vw), 220px), var(--cover-limit, 220px));
  }
  /* 登录、体验和页眉约占 518px；短屏让题图与飞行动画共用剩余高度。 */
  .auth-spread--login:has(.trial-trigger) {
    --cover-limit: max(96px, 100svh - 534px);
  }
  .introduction { height: var(--cover-height); max-height: 220px; border-radius: 20px; }
  /* 有体验入口时，失焦校验不能让它在按下与松开之间移位。 */
  .auth-spread--login:not(:has(.trial-trigger)):has(.is-error) :is(.introduction, .login-flight) {
    display: none;
  }
  .illustration-caption {
    padding:44px 20px 15px;
    background:linear-gradient(15deg, #19152fe8, #211c364a 50%, transparent 75%);
  }
  .illustration-caption p, .volume-label, .wordmark small { display:none; }
  .auth-card { padding:22px; }
}
@media (min-width:781px) and (max-width:1040px) {
  .auth-spread--login, .auth-spread--form { grid-template-columns:minmax(0, 1fr) minmax(330px, 39vw); }
  .introduction { height:clamp(420px, 52vw, 500px); }
  .illustration-caption { padding:70px 22px 24px; }
  .illustration-caption h2 { font-size:30px; }
  .illustration-caption p { font-size:13px; }
}
@media (prefers-reduced-motion:no-preference) {
  :global(:root:not(.reduce-motion) body:has(.auth-page)) { transition:background-color 1.25s ease; }
}
@media (prefers-reduced-motion:no-preference) {
  /* 字色在底色越过中间亮度时快速交接，避免灰底上长时间停着灰字。 */
  .changing-theme { --ink-delay:.235s; }
  :root.dark .changing-theme { --ink-delay:.44s; }
  .changing-theme .auth-card,
  .changing-theme .masthead,
  .changing-theme :deep(:is(.wordmark, .wordmark small, .popover-trigger, h1, .auth-eyebrow, .auth-subtitle,
    .el-form-item__label, .el-input__wrapper, .el-input__inner, .el-input__suffix, .el-button,
    .auth-links a, .trial-trigger, .trial-back, .trial-option, .trial-name, .trial-entry p, .trial-submit)) {
    transition:background-color 1.25s ease, border-color 1.1s ease, box-shadow 1s ease,
      color .065s ease var(--ink-delay), transform var(--dur) var(--ease);
  }
  .changing-theme :deep(.el-input__inner::placeholder) { transition:color .065s ease var(--ink-delay); }
}
</style>
