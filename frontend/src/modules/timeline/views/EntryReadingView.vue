<script setup lang="ts">
import { computed, ref } from 'vue'
import { useRoute } from 'vue-router'
import { ElDialog } from 'element-plus'
import ResourceState from '@/shared/components/ResourceState.vue'
import AppImage from '@/shared/components/AppImage.vue'
import { renderMarkdown } from '@/shared/utils/markdown'
import TimelineBreadcrumb from '../components/TimelineBreadcrumb.vue'
import { useTimeline } from '../composables/useTimeline'
import { ENTRY_TYPES, ENTRY_LABELS, type EntryType } from '../types/timeline'

const route = useRoute()
const timeline = useTimeline()
const type = String(route.params.type) as EntryType
const date = String(route.params.date)
const id = String(route.params.id)
const { data, error, loading, retry } = timeline.load(async () => {
  if (!ENTRY_TYPES.includes(type)) throw new Error('找不到这种记录')
  return timeline.entry(type, id)
})
const html = computed(() => renderMarkdown(data.value?.content ?? ''))
const openPhoto = ref(false)
const photo = ref('')
function showPhoto(src: string) {
  photo.value = src
  openPhoto.value = true
}
</script>

<template>
  <div class="app-page reading-page">
    <TimelineBreadcrumb :year="Number(date.slice(0, 4))" :month="Number(date.slice(5, 7))" :date="date" reading />
    <ResourceState :loading="loading" :error="error" label="正在读取这一页…" @retry="retry">
      <article v-if="data" class="reading-sheet">
        <p class="folio-kicker">{{ ENTRY_LABELS[type] }} / {{ data.date }}</p>
        <h1 class="folio-title">{{ data.title }}</h1>
        <div v-if="data.content" class="reading-text" v-html="html" />
        <section v-if="data.understanding" class="reading-note"><h2>当时的理解</h2><p>{{ data.understanding }}</p></section>
        <section v-if="data.questions" class="reading-note"><h2>还想弄明白</h2><p>{{ data.questions }}</p></section>
        <div v-if="data.mediaIds.length" class="reading-photos">
          <template v-for="media in data.mediaIds" :key="media">
            <button v-if="timeline.cover(media)" class="reading-photo" type="button" aria-label="查看原图" @click="showPhoto(timeline.cover(media)!)">
              <AppImage :src="timeline.cover(media)" alt="这条记录的照片" />
            </button>
          </template>
        </div>
        <p v-if="data.tagNames.length" class="reading-tags">{{ data.tagNames.join(' · ') }}</p>
        <footer>
          <RouterLink class="quiet-button" :to="timeline.dayLink(data.date)">← 返回这一天</RouterLink>
          <RouterLink v-if="!timeline.demo.value && type === 'diary'" class="quiet-button" :to="'/manage/diaries/' + id + '/edit'">编辑日记</RouterLink>
        </footer>
      </article>
    </ResourceState>
    <ElDialog v-model="openPhoto" title="记录照片" width="min(880px, calc(100vw - 32px))" destroy-on-close>
      <img :src="photo" alt="记录照片原图" class="full-photo">
    </ElDialog>
  </div>
</template>

<style scoped>
.reading-page { max-width: 820px; }
.reading-sheet { border: 1px solid var(--line); border-radius: var(--radius-card); background: var(--surface); padding: clamp(16px, 5vw, 46px); overflow-wrap: anywhere; }
.reading-text { font-size: 16px; line-height: 1.85; }
.reading-text :deep(p), .reading-text :deep(ul), .reading-text :deep(ol), .reading-text :deep(blockquote) { margin: 0 0 1em; }
.reading-text :deep(ul) { list-style: disc; padding-inline-start: 1.4em; }
.reading-text :deep(ol) { list-style: decimal; padding-inline-start: 1.4em; }
.reading-text :deep(blockquote) { border-inline-start: 2px solid var(--accent); padding-inline-start: 14px; color: var(--muted); }
.reading-text :deep(a) { color: var(--accent-deep); text-decoration: underline; }
.reading-text :deep(pre), .reading-text :deep(table) { max-width: 100%; overflow: auto; display: block; }
.reading-note { margin-top: 20px; }
.reading-note h2 { font: 600 18px var(--font-serif); }
.reading-note p { white-space: pre-wrap; margin-top: 5px; color: var(--ink-2); }
.reading-photos { display: grid; grid-template-columns: repeat(auto-fit, minmax(120px, 1fr)); gap: 10px; margin: 20px 0; }
.reading-photo { border: 0; background: none; padding: 0; }
.full-photo { max-height: 70dvh; width: 100%; object-fit: contain; }
.reading-tags { margin-top: 15px; color: var(--muted); }
footer { display: flex; flex-wrap: wrap; gap: 8px; margin-top: 25px; }
</style>
