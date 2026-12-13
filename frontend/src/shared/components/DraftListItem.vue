<script setup lang="ts">
import { EditPen } from '@element-plus/icons-vue'
import type { RouteLocationRaw } from 'vue-router'
import DraftActions from './DraftActions.vue'

defineProps<{
  to: RouteLocationRaw
  title: string
  recordDate?: string | null
  updatedAt: string
  busy: boolean
}>()
defineEmits<{ discard: [] }>()
</script>

<template>
  <li>
    <RouterLink :to="to">
      <time v-if="recordDate" class="date" :datetime="recordDate">
        <b>{{ recordDate.slice(8, 10) }}</b>
        {{ recordDate.slice(0, 7).replace('-', '.') }}
      </time>
      <EditPen v-else class="pen" aria-hidden="true" />
      <span class="draft-text">
        <strong>{{ title }}</strong>
        <time :datetime="updatedAt">更新于 {{ new Date(updatedAt).toLocaleString('zh-CN', { dateStyle: 'medium', timeStyle: 'short' }) }}</time>
      </span>
      <span class="resume">继续写 →</span>
    </RouterLink>
    <DraftActions :busy="busy" @discard="$emit('discard')" />
  </li>
</template>

<style scoped>
li, a { display: flex; align-items: center; gap: clamp(10px, 2vw, 20px); }
li + li { border-top: 1px solid var(--line); }
a { flex: 1; min-width: 0; padding: 18px 0; color: var(--ink); }
a:hover strong, .resume, .pen { color: var(--accent-deep); }
.date { display: grid; justify-items: center; color: var(--warm); font: var(--type-meta); }
.date b { font: 500 30px/1.15 var(--font-numeral); }
.pen { width: 24px; margin-inline: 6px; flex: none; }
.draft-text { display: grid; gap: 4px; flex: 1; min-width: 0; overflow-wrap: anywhere; }
strong { font: 600 18px/1.5 var(--font-serif); }
.draft-text time { color: var(--muted); font: var(--type-meta); }
@media (max-width: 600px) {
  .resume { display: none; }
}
</style>
