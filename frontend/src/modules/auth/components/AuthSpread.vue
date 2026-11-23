<script setup lang="ts">
import studio from '@/modules/timeline/demo/studio.svg'
import ThemeSelect from '@/shared/components/ThemeSelect.vue'
defineProps<{ title: string }>()
</script>
<template>
  <main class="auth-page">
    <header><RouterLink to="/demo" class="wordmark">MyLife</RouterLink><ThemeSelect /></header>
    <div class="auth-spread">
      <section class="sample">
        <img :src="studio" alt="桌上的陶杯与窗边的光" />
        <p class="dateline">2023 年 4 月 · 年鉴</p>
        <h1>桌上的第一只杯子</h1>
        <p>杯口不太圆，把手也有一点斜。我还是把它放在桌上，用它喝早上的第一杯水。</p>
      </section>
      <section class="auth-card"><h2>{{ title }}</h2><slot /></section>
    </div>
  </main>
</template>
<style scoped>
.auth-page { max-width: 1420px; margin: auto; padding: 0 clamp(22px,6vw,96px) 48px; }
header { display:flex; justify-content:space-between; align-items:center; padding:24px 0; }
.wordmark { font:italic 600 32px Georgia,serif; color:var(--ink); }
.auth-spread { display:grid; grid-template-columns: 1.4fr 1fr; gap:8%; align-items:center; min-height:78dvh; }
.sample { padding-block:32px; }
.sample img { width:min(440px,100%); aspect-ratio: 1.95; object-fit:cover; border-radius:4px; }
.dateline { color:var(--muted); font-size:14px; margin-top:24px; }
h1 { font:500 clamp(30px,4vw,58px)/1.4 var(--font-serif); margin:12px 0; }
.sample p:last-child { color:var(--ink-2); line-height:1.85; max-width:32em; }
.auth-card { border-left:1px solid var(--line); padding:44px 0 44px 12%; }
h2 { font:500 clamp(26px,3vw,37px) var(--font-serif); margin-bottom:32px; }
section.auth-card :deep(.submit-btn) { width:100%; min-height:44px; }
.auth-card :deep(.el-input__wrapper) { min-height:42px; }
.auth-card :deep(.auth-links) { display:flex; flex-wrap:wrap; align-items:center; justify-content:space-between; gap:12px; border-top:1px solid var(--line); margin-top:22px; padding-top:16px; font:14px var(--font-sans); color:var(--accent-deep); }
.auth-card :deep(.mock-hint) { margin-top:10px; color:var(--muted); font-size:13px; }
@media(max-width:700px) { .auth-spread { display:flex; flex-direction:column; align-items:stretch; gap:20px; } .auth-card { order:-1; border:0; padding:20px 0; } .sample { border-top:1px solid var(--line); } }
</style>
