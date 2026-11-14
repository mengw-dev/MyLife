<script setup lang="ts">
import { computed } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import ResourceState from '@/shared/components/ResourceState.vue'
import { parseDateKey, toDateKey, todayKey } from '@/shared/utils/date'
import TimelineBreadcrumb from '../components/TimelineBreadcrumb.vue'
import TimelineFilter from '../components/TimelineFilter.vue'
import EntrySummary from '../components/EntrySummary.vue'
import TimelinePager from '../components/TimelinePager.vue'
import { useTimeline } from '../composables/useTimeline'
import { ENTRY_LABELS, ENTRY_TYPES, type EntryType } from '../types/timeline'

const route = useRoute()
const router = useRouter()
const timeline = useTimeline()
const date = computed(() => String(route.params.date))
const year = computed(() => Number(date.value.slice(0, 4)))
const month = computed(() => Number(date.value.slice(5, 7)))
const { data, error, loading, retry } = timeline.load(() => timeline.day(date.value))
const groupKey = { diary: 'diaries', study: 'studyRecords', event: 'events' } as const
const groups = computed(() => ENTRY_TYPES.filter(type => !timeline.types.value || timeline.types.value.split(',').includes(type)))
const isEmpty = computed(() => !!data.value && groups.value.every(type => data.value!.pagination[type].total === 0))

function shift(delta: number) {
  const day = parseDateKey(date.value)
  day.setDate(day.getDate() + delta)
  if (day.getFullYear() >= 1000 && day.getFullYear() <= 9999) {
    void router.push(timeline.dayLink(toDateKey(day)))
  }
}

function paginate(type: EntryType, page: number) {
  timeline.paginate(type + 'Page', page)
}
</script>

<template>
  <div class="app-page folio-page">
    <TimelineBreadcrumb v-if="year && month" :year="year" :month="month" :date="date" />
    <p class="folio-kicker">{{ date > todayKey() ? '未来日期' : '当日记录' }}</p>
    <h1 class="folio-title">{{ date }}</h1>
    <div class="folio-tools">
      <TimelineFilter :types="timeline.types.value" @change="timeline.filter" />
      <div class="folio-navigation">
        <button type="button" class="quiet-button" :disabled="date === '1000-01-01'" @click="shift(-1)">‹ 前一天</button>
        <button type="button" class="quiet-button" :disabled="date === '9999-12-31'" @click="shift(1)">后一天 ›</button>
      </div>
    </div>
    <ResourceState :loading="loading" :error="error" label="正在打开这一天…" @retry="retry">
      <template v-if="data">
        <section v-if="isEmpty" class="empty-day">
          <h2>这一天没有匹配的记录</h2>
          <p>有些日子安静地留在了记忆里。</p>
          <RouterLink v-if="!timeline.demo.value" class="primary-link" :to="{ path: '/manage/diaries/new', query: { recordDate: date } }">补写这一天</RouterLink>
        </section>
        <div v-else class="record-groups">
          <section v-for="type in groups" :key="type" class="record-group">
            <h2>{{ ENTRY_LABELS[type] }} <span>{{ data.pagination[type].total }}</span></h2>
            <EntrySummary v-for="entry in data[groupKey[type]]" :key="entry.id" :entry="entry" />
            <p v-if="!data[groupKey[type]].length" class="text-muted">这一页没有记录。</p>
            <TimelinePager :page="data.pagination[type]" :label="ENTRY_LABELS[type] + '分页'" @change="paginate(type, $event)" />
          </section>
        </div>
      </template>
    </ResourceState>
  </div>
</template>

<style scoped>
.record-groups { display: grid; gap: 19px; }
.record-group, .empty-day { padding: clamp(16px, 3vw, 25px); border: 1px solid var(--line); background: var(--surface); border-radius: var(--radius-card); }
.record-group h2, .empty-day h2 { font: 600 23px var(--font-serif); margin-bottom: 6px; }
.record-group h2 span { color: var(--muted); font: 14px var(--font-sans); margin-left: 6px; }
.empty-day p { margin-bottom: 14px; color: var(--muted); }
</style>
