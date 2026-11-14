<script setup lang="ts">
import { useTimeline } from '../composables/useTimeline'
const props = defineProps<{ year: number; month?: number; date?: string; reading?: boolean }>()
const timeline = useTimeline()
const yearName = () => props.year + ' 年'
</script>

<template>
  <nav class="timeline-crumbs" aria-label="时间线位置">
    <RouterLink :to="timeline.href()">{{ timeline.demo.value ? '示例年鉴' : '人生时间线' }}</RouterLink>
    <span aria-hidden="true">/</span>
    <RouterLink v-if="month" :to="timeline.yearLink(year)">{{ yearName() }}</RouterLink>
    <span v-else aria-current="page">{{ yearName() }}</span>
    <template v-if="month">
      <span aria-hidden="true">/</span>
      <RouterLink v-if="date" :to="timeline.monthLink(year, month)">{{ month }} 月</RouterLink>
      <span v-else aria-current="page">{{ month }} 月</span>
    </template>
    <template v-if="date">
      <span aria-hidden="true">/</span>
      <RouterLink v-if="reading" :to="timeline.dayLink(date)">{{ date.slice(8) }} 日</RouterLink>
      <span v-else aria-current="page">{{ date.slice(8) }} 日</span>
    </template>
    <span v-if="reading" aria-current="page"> / 阅读</span>
  </nav>
</template>
