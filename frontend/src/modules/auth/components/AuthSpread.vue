<script setup lang="ts">
import { computed } from 'vue'
import { useRoute } from 'vue-router'
import journalIllustration from '../assets/riverside-journal-v2.webp'
import nightIllustration from '../assets/riverside-journal-v2-night.webp'
import ThemeSelect from '@/shared/components/ThemeSelect.vue'
import AppBackButton from '@/shared/components/AppBackButton.vue'

const props = defineProps<{ title: string; layout?: 'login' }>()
const route = useRoute()
const subtitle = computed(() => {
  if (props.title === '登录') return '继续书写，也继续回看。'
  if (props.title === '创建账号') return '为每一个值得记住的日子，留一页。'
  return '找回通往那些日子的钥匙。'
})
</script>

<template>
  <main class="auth-page">
    <header class="masthead">
      <div class="masthead-leading">
        <AppBackButton v-if="route.name !== 'login'" fallback="/login" label="返回登录" />
        <RouterLink to="/" class="wordmark" aria-label="MyLife 首页">
          <span class="wordmark-symbol" aria-hidden="true">M</span>
          <span>MyLife</span>
        </RouterLink>
      </div>
      <ThemeSelect />
    </header>
    <div class="auth-spread" :class="{ 'auth-spread--login': layout === 'login', 'auth-spread--form': layout !== 'login' }">
      <section class="introduction" aria-labelledby="product-title">
        <img class="spread-day" :src="journalIllustration" width="1600" height="1600" alt="河边的柳树下，一位骑行者停好自行车，坐在岸边写日记。">
        <img class="spread-night" :src="nightIllustration" width="1600" height="1600" alt="" aria-hidden="true">
        <div class="introduction-topline" aria-hidden="true"><span>MY PRIVATE ALMANAC</span><i /></div>
        <div class="illustration-caption">
          <span class="volume-label">VOL. 01 · 每一个平凡的日子</span>
          <h2 id="product-title">你的私人年鉴</h2>
          <p>把日常、所学与重要时刻，写成可以慢慢回看的人生。</p>
        </div>
      </section>
      <section class="auth-card">
        <p class="auth-eyebrow">{{ title === '登录' ? '欢迎回来' : title === '创建账号' ? '新的篇章' : '账号帮助' }}</p>
        <h1>{{ title }}</h1>
        <p class="auth-subtitle">{{ subtitle }}</p>
        <slot />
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
.wordmark-symbol { display: none; }
.masthead :deep(.popover-trigger) { background: transparent; border-color: var(--line); font-size: 13px; }
.auth-spread {
  display: grid;
  grid-template-columns: minmax(0, 1fr) minmax(320px, 420px);
  gap: clamp(40px, 7vw, 120px);
  align-items: center;
  min-height: calc(100svh - var(--header-height) - 40px);
  padding-block: clamp(16px, 3vh, 40px);
}
.introduction {
  position: relative;
  display: grid;
  height: clamp(360px, 62svh, 620px);
  overflow: hidden;
  isolation: isolate;
  border-radius: 28px 28px 84px 28px;
  background: #3e3650;
  box-shadow: var(--shadow-float);
}
.introduction::after {
  content: '';
  position: absolute;
  inset: 12px;
  z-index: 1;
  border: 1px solid rgb(255 255 255 / 28%);
  border-radius: 19px 19px 72px 19px;
  pointer-events: none;
}
.introduction > img,
.introduction-topline,
.illustration-caption { grid-area: 1 / 1; }
.introduction img {
  display: block;
  width: 100%;
  height: 100%;
  min-height: 0;
  aspect-ratio: 3 / 2;
  object-fit: cover;
}
:root:not(.reduce-motion) .introduction img { animation: ml-ken-burns 26s ease-in-out infinite alternate; }
/* 昼/夜同源同构图：叠放渐隐，切换主题像同一场景入夜，而非换一张画 */
.spread-night { opacity: 0; transition: opacity .9s var(--ease); }
:root.dark .spread-night { opacity: 1; }
.introduction-topline {
  z-index: 2;
  align-self: start;
  display: flex;
  align-items: center;
  gap: 14px;
  padding: 30px 34px;
  color: rgb(255 255 255 / 86%);
  font: 550 10px/1.4 var(--font-sans);
  letter-spacing: .2em;
}
.introduction-topline i { width: 38px; height: 1px; background: currentColor; opacity: .55; }
.illustration-caption {
  align-self: end;
  z-index: 2;
  padding: 110px clamp(26px, 3.4vw, 48px) clamp(30px, 4vw, 48px);
  color: white;
  background: linear-gradient(transparent, rgb(30 26 40 / 36%) 35%, rgb(30 26 40 / 88%));
}
.volume-label { display: block; margin-bottom: 13px; color: rgb(255 255 255 / 72%); font: 500 10px/1.5 var(--font-sans); letter-spacing: .12em; }
.illustration-caption h2 { margin: 0 0 12px; color: inherit; font: 550 clamp(34px, 3.5vw, 52px)/1.22 var(--font-serif); letter-spacing: -.045em; }
.illustration-caption p { max-width: 31em; margin: 0; color: rgb(255 255 255 / 88%); font: 400 15px/1.85 var(--font-sans); }
.auth-card {
  position: relative;
  display: flex;
  flex-direction: column;
  justify-content: center;
  padding: clamp(24px, 3vw, 36px);
  border: 1px solid var(--line);
  border-radius: 24px;
  background: var(--surface);
  box-shadow: var(--shadow-card);
}
.auth-card::before {
  content: '';
  position: absolute;
  top: 0;
  left: clamp(30px, 3.4vw, 44px);
  width: 42px;
  height: 3px;
  border-radius: 0 0 3px 3px;
  background: var(--accent);
}
.auth-eyebrow { margin-bottom: 12px; color: var(--warm); font: 600 11px/1.5 var(--font-sans); letter-spacing: .18em; }
h1 { margin: 0; font: 600 clamp(32px, 3vw, 40px)/1.25 var(--font-serif); letter-spacing: -.04em; }
.auth-subtitle { margin: 10px 0 20px; color: var(--muted); font: 400 14px/1.75 var(--font-sans); }
.auth-card :deep(.submit-btn) { width: 100%; min-height: 46px; margin-top: 6px; }
.auth-card :deep(.el-input__wrapper) { min-height: 46px; background: var(--bg); }
.auth-card :deep(.el-form-item__label) { margin-bottom: 7px; font-weight: 550; }
.auth-card :deep(.auth-links) { display: flex; justify-content: center; flex-wrap: wrap; gap: 4px 24px; margin-top: 18px; color: var(--muted); font-size: 14px; }
.auth-card :deep(.auth-links a) { display: inline-flex; align-items: center; min-height: 32px; }
.auth-card :deep(.auth-links a:hover) { text-decoration: underline; text-underline-offset: 4px; }
:root:not(.reduce-motion) .introduction { animation: ml-rise-in .55s var(--ease-out) both; }
:root:not(.reduce-motion) .auth-card { animation: ml-rise-in .55s var(--ease-out) .12s both; }
@media (min-width: 781px) {
  .auth-spread--login { grid-template-columns: minmax(0, 1fr) minmax(350px, 430px); }
}
@media (max-width: 780px) {
  .auth-spread { display: flex; flex-direction: column; align-items: stretch; gap: 20px; min-height: auto; padding-block: 16px 0; }
  .auth-card { order: -1; }
  .introduction { height: auto; min-height: 0; max-height: 26svh; aspect-ratio: 16 / 9; border-radius: 24px 24px 56px 24px; }
  .illustration-caption { padding: 48px 24px 20px; }
  .illustration-caption h2 { font-size: 26px; margin-bottom: 6px; }
  .illustration-caption p { font-size: 13px; }
  .introduction-topline { padding: 18px 22px; }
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
</style>
