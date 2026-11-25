<script setup lang="ts">
import journalIllustration from '../assets/riverside-journal.webp'
import nightIllustration from '../assets/riverside-journal-night.webp'
import ThemeSelect from '@/shared/components/ThemeSelect.vue'
import { useTheme } from '@/shared/composables/useTheme'

withDefaults(defineProps<{ title: string; demoPath?: string }>(), { demoPath: '/demo' })
const { isDark } = useTheme()
</script>

<template>
  <main class="auth-page">
    <header class="masthead">
      <RouterLink to="/demo" class="wordmark">MyLife</RouterLink>
      <ThemeSelect />
    </header>
    <div class="auth-spread">
      <section class="introduction" aria-labelledby="product-title">
        <img :src="isDark ? nightIllustration : journalIllustration" width="1536" height="1024" alt="河边的柳树下，一位骑行者停好自行车，坐在岸边写日记。">
        <div class="illustration-caption">
          <h2 id="product-title">你的私人年鉴</h2>
          <p>记下日常、所学和重要时刻，沿着时间线慢慢回看。</p>
          <RouterLink :to="demoPath" class="demo-link">翻阅公开年鉴 <span aria-hidden="true">→</span></RouterLink>
        </div>
      </section>
      <section class="auth-card"><h1>{{ title }}</h1><slot /></section>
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
  padding-block: 18px;
  border-bottom: 1px solid var(--line);
}
.wordmark { color: var(--ink); font: italic 600 30px/1.2 Georgia, serif; }
.masthead :deep(.popover-trigger) { background: transparent; border-color: var(--line); font-size: 13px; }
.auth-spread {
  display: grid;
  grid-template-columns: minmax(0, 1fr) minmax(310px, 420px);
  gap: clamp(48px, 8.5vw, 156px);
  align-items: center;
  min-height: calc(100svh - 124px);
  padding-block: clamp(28px, 5vh, 64px);
}
.introduction {
  display: grid;
  overflow: hidden;
  isolation: isolate;
  border-radius: var(--radius-card);
  background: #203739;
}
.introduction > * { grid-area: 1 / 1; }
.introduction img {
  display: block;
  width: 100%;
  height: 100%;
  min-height: 0;
  aspect-ratio: 3 / 2;
  object-fit: cover;
}
.illustration-caption {
  align-self: end;
  z-index: 1;
  padding: 72px clamp(20px, 3vw, 42px) clamp(22px, 3vw, 36px);
  color: white;
  background: linear-gradient(transparent, rgb(11 27 37 / 78%));
}
.illustration-caption h2 { margin: 0 0 8px; color: inherit; font: 500 clamp(30px, 3vw, 46px)/1.25 var(--font-serif); }
.illustration-caption p { margin: 0; font: 400 15px/1.7 var(--font-sans); }
.demo-link {
  display: inline-flex;
  gap: 8px;
  align-items: center;
  min-height: 36px;
  margin-top: 8px;
  color: white;
  font-size: 14px;
  text-decoration: underline;
  text-underline-offset: 4px;
}
.demo-link:focus-visible { outline-color: white; }
.auth-card { padding: 32px clamp(20px, 3vw, 36px); background: var(--surface); border: 1px solid var(--line); border-radius: var(--radius-card); }
h1 { font: 600 26px/1.4 var(--font-sans); margin: 0 0 26px; }
.auth-card :deep(.submit-btn) { width: 100%; min-height: 44px; }
.auth-card :deep(.el-input__wrapper) { min-height: 44px; background:var(--bg); }
.auth-card :deep(.el-form-item__label) { margin-bottom:6px; font-weight:500; }
.auth-card :deep(.auth-links) { text-align:center; margin-top:18px; color:var(--muted); font-size:14px; }
.auth-card :deep(.auth-links a:hover) { text-decoration:underline; text-underline-offset:3px; }
.auth-card :deep(.mock-hint) { margin-top: 10px; color: var(--muted); font-size: 13px; }
@media (max-width: 780px) {
  .auth-spread { display: flex; flex-direction: column; align-items: stretch; gap: 28px; min-height: auto; padding-block: 24px 0; }
  .auth-card { order: -1; }
  .illustration-caption { padding: 48px 18px 16px; }
  .illustration-caption h2 { font-size: 26px; }
  .illustration-caption p { font-size: 14px; }
}
</style>
