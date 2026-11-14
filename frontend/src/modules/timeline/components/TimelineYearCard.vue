<script setup lang="ts">
import type { RouteLocationRaw } from 'vue-router'
import AppImage from '@/shared/components/AppImage.vue'
import type { TimelineYearSummary } from '../types/timeline'

defineProps<{ year: TimelineYearSummary; to: RouteLocationRaw; cover?: string | null; index: number }>()
</script>

<template>
  <article :id="'chapter-' + year.year" class="year-card">
    <div class="year-heading">
      <span class="chapter-number">CHAPTER {{ String(index + 1).padStart(2, '0') }}</span>
      <span class="year-number">{{ year.year }}<span class="year-unit">年</span></span>
    </div>
    <div class="chapter" :class="{ 'has-cover': cover }">
      <div class="chapter-copy">
        <h2>{{ year.title || '这一年的记录' }}</h2>
        <p v-if="year.summary" class="chapter-summary">{{ year.summary }}</p>
        <p v-else class="chapter-summary">{{ year.hasRecords ? '翻开这一章，看看那些日子留下了什么。' : '这里可以写下这一年的回顾。' }}</p>
        <ul v-if="year.hasRecords" class="counts" aria-label="记录数量">
          <li v-if="year.diaryCount">生活 {{ year.diaryCount }}</li>
          <li v-if="year.studyCount">学习 {{ year.studyCount }}</li>
          <li v-if="year.eventCount">事件 {{ year.eventCount }}</li>
        </ul>
        <RouterLink :to="to" class="chapter-link" :aria-label="'翻开 ' + year.year + ' 年'">翻开这一年 <span aria-hidden="true">↗</span></RouterLink>
      </div>
      <AppImage v-if="cover" class="chapter-cover" :src="cover" :alt="year.year + ' 年度封面'" ratio="16 / 10" />
    </div>
  </article>
</template>

<style scoped>
.year-card { display: grid; grid-template-columns: clamp(104px, 14vw, 176px) minmax(0, 1fr); gap: clamp(14px, 3vw, 32px); position: relative; scroll-margin-top: 90px; padding: 8px 0 38px 25px; border-left: 1px solid var(--line-strong); }
.year-card::before { content: ''; width: 9px; height: 9px; border-radius: 50%; background: var(--accent); position: absolute; top: 23px; left: -5px; box-shadow: 0 0 0 5px var(--bg); }
.year-card:last-child { border-image: linear-gradient(var(--line-strong), transparent) 1; }
.year-heading { display: grid; align-content: start; gap: 6px; }
.chapter-number { color: var(--warm); font-size: 10px; letter-spacing: .16em; }
.year-number { display: block; color: var(--accent-deep); font: 400 clamp(37px, 5.5vw, 62px)/1 var(--font-numeral); }
.year-unit { margin-left: 5px; color: var(--muted); font: 13px var(--font-sans); }
.chapter { background: var(--surface); border: 1px solid var(--line); border-radius: var(--radius-card); padding: clamp(17px, 3vw, 30px); min-width: 0; box-shadow: var(--shadow-card); }
.chapter.has-cover { display: grid; align-items: center; grid-template-columns: minmax(0, 1fr) minmax(140px, .85fr); gap: clamp(14px, 2vw, 24px); }
.chapter h2 { margin: 0; color: var(--ink); font: 600 clamp(20px, 2.5vw, 31px)/1.35 var(--font-serif); overflow-wrap: anywhere; }
.chapter-summary { margin: 10px 0 12px; color: var(--ink-2); line-height: 1.8; overflow-wrap: anywhere; }
.counts { list-style: none; margin: 0; padding: 0; display: flex; flex-wrap: wrap; gap: 6px 15px; color: var(--muted); font-size: 12px; }
.chapter-link { display: inline-flex; align-items: center; gap: 10px; margin-top: 10px; min-height: 40px; color: var(--accent-deep); font-weight: 600; }
.chapter-link:hover { text-decoration: underline; text-underline-offset: .3em; }
@media (max-width: 820px) { .chapter.has-cover { grid-template-columns: minmax(0, 1fr); } .chapter-cover { max-width: 340px; } }
@media (max-width: 580px) { .year-card { grid-template-columns: 1fr; padding-left: 14px; gap: 10px; padding-bottom: 25px; } .year-card::before { top: 22px; } .year-heading { display: flex; flex-direction: row-reverse; justify-content: flex-end; align-items: baseline; gap: 10px; } .chapter-number { font-size: 9px; } }
</style>
