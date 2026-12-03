<script setup lang="ts">
import { computed, ref } from 'vue'
import { usePreviewStore } from '@/stores/preview'
import { useTimelineStore } from '../stores/timeline'
import { fetchDayDetail } from '../api/timeline.api'
import { useResource } from '@/shared/composables/useResource'
import { diaryChanges, diaryDelta } from '../utils/preview'
import AppImage from '@/shared/components/AppImage.vue'
import { mediaThumbnailUrl } from '@/shared/utils/media'

const emit = defineEmits<{ 'open-full': [date: string] }>()
const preview = usePreviewStore()
const timeline = useTimelineStore()
const zoom = ref<'year' | 'month' | 'day'>('day')
const changes = computed(() => diaryChanges(preview.draft))
const date = computed(() => changes.value.at(-1)?.date)
const cover = computed(() => preview.draft?.mediaIds?.[0])
const targetDelta = computed(() => date.value ? diaryDelta(preview.draft, date.value) : 0)
const affected = computed(() => {
  const length = zoom.value === 'year' ? 4 : zoom.value === 'month' ? 7 : 10
  return [...new Set(changes.value.map(item => item.date.slice(0, length)))]
    .map(prefix => ({ prefix, change: diaryDelta(preview.draft, prefix) }))
})
const { data: day, loading, error, retry } = useResource(async () => {
  void timeline.revision
  return date.value ? fetchDayDetail(date.value, { types: 'diary', pageSize: 1 }) : null
})
</script>

<template>
  <div class="timeline-preview">
    <p v-if="!preview.draft" class="preview-intro">修改标题、正文或日期，这里会显示日记在年鉴中的位置。</p>
    <p v-else-if="!date" class="preview-intro">选择有效的记录日期后即可预览。</p>
    <template v-else>
      <div class="preview-levels" role="group" aria-label="预览层级">
        <button v-for="level in (['year', 'month', 'day'] as const)" :key="level" type="button"
          :aria-pressed="zoom === level" @click="zoom = level">{{ level === 'year' ? '年' : level === 'month' ? '月' : '日' }}</button>
      </div>
      <ul class="preview-effects" aria-label="预计日记数量变化">
        <li v-for="item in affected" :key="item.prefix">
          <span>{{ item.prefix }}</span><strong>{{ item.change === 0 ? '数量不变' : (item.change > 0 ? '+' : '') + item.change + ' 篇' }}</strong>
        </li>
      </ul>
      <article class="preview-entry">
        <p class="folio-kicker">{{ preview.saving ? '正在保存' : '草稿 · 尚未保存' }}</p>
        <h3>{{ preview.draft?.title || '未命名日记' }}</h3>
        <p v-if="preview.draft?.content" class="preview-text">{{ [...preview.draft.content].slice(0, 120).join('') }}</p>
        <AppImage v-if="cover" :src="mediaThumbnailUrl(cover)" alt="草稿照片" ratio="16 / 9" />
      </article>
      <p v-if="day && day.date === date" class="preview-intro">目标日现有 {{ day.counts.diaryCount }} 篇，预计 {{ Math.max(0, day.counts.diaryCount + targetDelta) }} 篇。</p>
      <p v-else-if="loading" class="preview-intro">正在读取正式统计…</p>
      <div v-else-if="error" class="preview-intro">正式统计暂不可用。<button type="button" class="quiet-button" @click="retry">重试</button></div>
      <button type="button" class="quiet-button" @click="emit('open-full', date)">查看目标日期 →</button>
    </template>
  </div>
</template>

<style scoped>
.timeline-preview { display: grid; gap: 12px; overflow-wrap: anywhere; }
.preview-intro { color: var(--muted); font-size: 13px; line-height: 1.65; }
.preview-levels { display: grid; grid-template-columns: repeat(3, 1fr); gap: 5px; }
.preview-levels button { background: var(--surface); color: var(--ink-2); border: 1px solid var(--line); border-radius: 6px; padding: 7px; }
.preview-levels button[aria-pressed="true"] { background: var(--accent-soft); border-color: var(--accent); color: var(--accent-deep); font-weight: 600; }
.preview-effects { list-style: none; margin: 0; padding: 0; }
.preview-effects li { display: flex; justify-content: space-between; gap: 6px; padding: 7px 0; border-bottom: 1px solid var(--line); font-size: 13px; }
.preview-effects strong { color: var(--accent-deep); }
.preview-entry { display: grid; gap: 6px; padding: 13px; background: var(--surface); border: 1px dashed var(--warm); border-radius: var(--radius); }
.preview-entry h3 { font: 600 19px var(--font-serif); }
.preview-text { color: var(--muted); font-size: 13px; white-space: pre-wrap; }
</style>
