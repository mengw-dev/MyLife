<script setup lang="ts">
import { computed } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import ResourceState from '@/shared/components/ResourceState.vue'
import MonthCalendar from '../components/MonthCalendar.vue'
import TimelineBreadcrumb from '../components/TimelineBreadcrumb.vue'
import TimelineFilter from '../components/TimelineFilter.vue'
import { useTimeline } from '../composables/useTimeline'

const route = useRoute()
const router = useRouter()
const timeline = useTimeline()
const year = computed(() => Number(route.params.year))
const month = computed(() => Number(route.params.month))
const { data, error, loading, retry } = timeline.load(() => timeline.month(year.value, month.value))

function navigateByMonths(delta: number) {
  const date = new Date(year.value, month.value - 1 + delta, 1)
  if (date.getFullYear() >= 1000 && date.getFullYear() <= 9999) {
    void router.push(timeline.monthLink(date.getFullYear(), date.getMonth() + 1))
  }
}
</script>

<template>
  <div class="app-page folio-page">
    <TimelineBreadcrumb :year="year" :month="month" />
    <p class="folio-kicker">月份日历</p>
    <h1 class="folio-title">{{ year }} 年 {{ month }} 月</h1>
    <div class="folio-tools">
      <TimelineFilter :types="timeline.types.value" @change="timeline.filter" />
      <div class="folio-navigation">
        <button type="button" class="quiet-button" :disabled="year === 1000 && month === 1" @click="navigateByMonths(-1)">‹ 上个月</button>
        <button type="button" class="quiet-button" :disabled="year === 9999 && month === 12" @click="navigateByMonths(1)">下个月 ›</button>
      </div>
    </div>
    <ResourceState :loading="loading" :error="error" label="正在翻日历…" @retry="retry">
      <template v-if="data">
        <p v-if="!data.length" class="calendar-note">这个月没有匹配的记录。仍可以翻开任意一天。</p>
        <MonthCalendar :year="year" :month="month" :days="data" @select="router.push(timeline.dayLink($event))" />
      </template>
    </ResourceState>
  </div>
</template>

<style scoped>
.calendar-note { margin: 0 0 12px; color: var(--muted); }
</style>
