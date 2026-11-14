<script setup lang="ts">
import { computed } from 'vue'
import { useRoute } from 'vue-router'
import AppImage from '@/shared/components/AppImage.vue'
import ResourceState from '@/shared/components/ResourceState.vue'
import EntrySummary from '../components/EntrySummary.vue'
import TimelineBreadcrumb from '../components/TimelineBreadcrumb.vue'
import TimelineFilter from '../components/TimelineFilter.vue'
import TimelinePager from '../components/TimelinePager.vue'
import { useTimeline } from '../composables/useTimeline'

const route = useRoute()
const timeline = useTimeline()
const year = computed(() => Number(route.params.year))
const { data, error, loading, retry } = timeline.load(() => timeline.year(year.value))
</script>

<template>
  <div class="app-page folio-page">
    <TimelineBreadcrumb :year="year" />
    <ResourceState :loading="loading" :error="error" label="正在打开这一年…" @retry="retry">
      <template v-if="data">
        <header class="year-feature">
          <div>
            <p class="folio-kicker">年度章节</p>
            <p class="folio-number">{{ year }}</p>
            <h1>{{ data.title || '这一年的记录' }}</h1>
            <p v-if="data.summary" class="folio-description">{{ data.summary }}</p>
          </div>
          <AppImage v-if="data.coverMediaId" class="year-cover" :src="timeline.cover(data.coverMediaId)" alt="这一年的封面" ratio="16 / 10" />
        </header>
        <div class="folio-tools">
          <TimelineFilter :types="timeline.types.value" @change="timeline.filter" />
          <div class="folio-navigation">
            <RouterLink v-if="year > 1000" class="quiet-button" :to="timeline.yearLink(year - 1)">‹ 上一年</RouterLink>
            <RouterLink v-if="year < 9999" class="quiet-button" :to="timeline.yearLink(year + 1)">下一年 ›</RouterLink>
          </div>
        </div>
        <section class="folio-section">
          <h2>翻到某个月</h2>
          <div class="month-grid">
            <RouterLink v-for="month in data.months" :key="month.month" :to="timeline.monthLink(year, month.month)"
              class="month-tile" :class="{ marked: month.hasRecords }">
              <span class="month-name">{{ month.month }}<small> 月</small></span>
              <span v-if="month.hasRecords" class="month-counts">
                <span v-if="month.diaryCount">生活 {{ month.diaryCount }}</span>
                <span v-if="month.studyCount">学习 {{ month.studyCount }}</span>
                <span v-if="month.eventCount">事件 {{ month.eventCount }}</span>
              </span>
              <span v-else class="month-counts">未记下</span>
            </RouterLink>
          </div>
        </section>
        <section v-if="data.eventPagination.total || data.eventPagination.page > 1" class="folio-section">
          <h2>这一年的重要时刻</h2>
          <EntrySummary v-for="entry in data.events" :key="entry.id" :entry="entry" show-date />
          <p v-if="!data.events.length" class="text-muted">这一页没有记录。</p>
          <TimelinePager :page="data.eventPagination" label="年度事件分页" @change="timeline.paginate('eventPage', $event)" />
        </section>
      </template>
    </ResourceState>
  </div>
</template>

<style scoped>
.year-feature { display: grid; grid-template-columns: minmax(0, 1fr); align-items: center; gap: 22px; padding: clamp(20px, 4vw, 40px); border: 1px solid var(--line); background: var(--surface); border-radius: var(--radius-card); }
.year-feature:has(.year-cover) { grid-template-columns: minmax(0, 1fr) minmax(200px, .8fr); }
.folio-number { font: 400 clamp(50px, 8vw, 90px)/1 var(--font-numeral); color: var(--accent-deep); margin: 10px 0; }
.year-feature h1 { font: 600 clamp(23px, 3vw, 35px)/1.35 var(--font-serif); overflow-wrap: anywhere; }
.month-grid { display: grid; grid-template-columns: repeat(4, minmax(0, 1fr)); gap: 10px; }
.month-tile { padding: 12px 14px; min-height: 80px; display: flex; flex-direction: column; gap: 4px; border: 1px solid var(--line); background: var(--surface); border-radius: var(--radius); color: var(--ink-2); }
.month-tile.marked { border-color: var(--accent); }
.month-tile:hover { background: var(--accent-soft); }
.month-name { font: 24px var(--font-numeral); }
.month-name small, .month-counts { font: 12px var(--font-sans); color: var(--muted); }
.month-counts { display: flex; flex-wrap: wrap; gap: 4px 8px; }
@media (max-width: 610px) { .year-feature:has(.year-cover) { grid-template-columns: 1fr; } .month-grid { grid-template-columns: repeat(3, minmax(0, 1fr)); } .month-tile { padding-inline: 8px; } }
</style>
