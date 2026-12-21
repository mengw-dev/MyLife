<script setup lang="ts">
import PageCorner from '@/modules/yearbook/components/PageCorner.vue'
import LibraryPhotos from './LibraryPhotos.vue'
import DiaryAfterthoughts from '@/modules/yearbook/components/DiaryAfterthoughts.vue'
import { elapsedDays } from '@/modules/yearbook/reading'
import { useScrollActivity } from './useScrollActivity'

import type { ReadingEntry } from '@/modules/timeline/types/timeline'
import { computed, ref, watch } from 'vue'
import { useAuthStore } from '@/stores/auth'
import { useRoute, useRouter } from 'vue-router'
import { fetchEntry } from '@/modules/timeline/api/timeline.api'
import { useTimelineStore } from '@/modules/timeline/stores/timeline'
import WeatherLabel from '@/shared/components/WeatherLabel.vue'
import RecordKind from '@/shared/components/RecordKind.vue'
import { useResource } from '@/shared/composables/useResource'
import LibraryActions from './LibraryActions.vue'
import { bookPage } from './catalog'
import ResourceState from '@/shared/components/ResourceState.vue'
import { renderMarkdown } from '@/shared/utils/markdown'
import { todayKey } from '@/shared/utils/date'
import { readLibraryTarget, itemKey, type LibraryItem, type LibraryTarget } from './library'
const props = defineProps<{
  item?: LibraryTarget
  pageOf: (date: string) => number
  manuscript: number
  busy: boolean
  prev?: LibraryItem
  next?: LibraryItem
  previousPage?: boolean
  nextPage?: boolean
}>()
const emit = defineEmits<{
  previousPage: []
  nextPage: []
  edit: [row: LibraryItem]
  remove: [item: LibraryTarget, data: ReadingEntry]
}>()
const auth = useAuthStore()
const afterthoughts = ref<InstanceType<typeof DiaryAfterthoughts>>()
const route=useRoute(), router=useRouter(), timeline=useTimelineStore()
const target = computed(() => props.item && itemKey(props.item))
const { data, loading, error, retry } = useResource(async () => {
  void auth.generation
  void timeline.revision
  const row = readLibraryTarget(target.value)
  return row ? fetchEntry(row.type, row.id) : null
})
const paper = ref<HTMLElement>()
watch([paper, () => props.manuscript], ([element, top]) => {
  if (element && top) element.scrollTop = top
}, { flush: 'post' })
const body = computed(() => renderMarkdown(data.value?.content || ''))
const folio = computed(() => data.value ? props.pageOf(data.value.date) : 0)
const { scrolling, onScroll } = useScrollActivity()
function goRecord(row: LibraryItem) {
  void router.push({name:'library', query:{...route.query, view:'split', item:itemKey(row), focusDate:row.date}})
}
function openRecordEditor() {
  if (props.item && data.value) emit('edit', { ...props.item, date: data.value.date, snippet: '' })
}
</script>
<template>
  <ResourceState v-if="item" :loading="loading" :error="error" @retry="retry">
    <article v-if="data" ref="paper" class="library-reading library-scroll" :class="{ scrolling }" @scroll.passive="onScroll"
      tabindex="0" :aria-label="data.title || '记录正文'">
      <PageCorner :key="itemKey(item)" :type="item.type" :id="item.id" />
      <div class="reading-meta">
        <p class="reading-date">
          <time :datetime="data.date">{{ data.date }}</time><span v-if="elapsedDays(data.date)">距今 {{ elapsedDays(data.date) }} 天</span><WeatherLabel v-if="data.weatherCode" :code="data.weatherCode" />
          <RecordKind :type="item.type" />
          <span v-if="data.date > todayKey()">计划</span>
        </p>
        <LibraryActions :date="data.date" :busy="busy || !!afterthoughts?.editing || !!afterthoughts?.busy" @edit="openRecordEditor" @remove="emit('remove', item, data)" />
      </div>
      <header class="reading-header">
        <h2>{{ data.title }}</h2>
      </header>
      <div v-if="body" class="prose" v-html="body"></div>
      <section v-if="data.understanding" class="reading-note"><h3>当时的理解</h3><p>{{ data.understanding }}</p></section>
      <section v-if="data.questions" class="reading-note"><h3>还想弄明白</h3><p>{{ data.questions }}</p></section>
      <LibraryPhotos v-if="data.illustrationId || data.mediaIds.length" :key="itemKey(item)"
        :illustration-id="data.illustrationId" :media-ids="data.mediaIds" :title="data.title" :date="data.date" />
      <DiaryAfterthoughts v-if="item.type === 'diary'" ref="afterthoughts" :key="item.id" :id="item.id" :date="data.date" :disabled="busy" />
      <nav class="reading-next" aria-label="继续读">
        <button v-if="prev" type="button" class="quiet-button" :title="prev.title || prev.date" @click="goRecord(prev)">← 上一篇</button>
        <button v-else-if="previousPage" type="button" class="quiet-button" @click="emit('previousPage')">← 上一篇</button>
        <button v-else type="button" class="quiet-button" disabled>上一篇</button>
        <RouterLink class="reading-folio" :to="bookPage(item, data.date, route.fullPath, false)">
          {{ folio ? '查看当天 · 第 ' + folio + ' 页' : '查看当天' }} <span aria-hidden="true">↗</span>
        </RouterLink>
        <button v-if="next" type="button" class="quiet-button" :title="next.title || next.date" @click="goRecord(next)">下一篇 →</button>
        <button v-else-if="nextPage" type="button" class="quiet-button" @click="emit('nextPage')">下一篇 →</button>
        <button v-else type="button" class="quiet-button" disabled>下一篇</button>
      </nav>
    </article>
  </ResourceState>
</template>
<style scoped>

.library-reading {
  --page-inset: clamp(18px, 2.6vw, 36px);
  --page-width: min(720px, 40 * var(--reading-font-size));
  --page-edge: color-mix(in srgb, var(--bg) 28%, var(--surface));
  --paper-wash: color-mix(in srgb, var(--surface) 55%, transparent);
  position: relative;
  display: flex;
  flex-direction: column;
  flex: 1;
  min-width: 0;
  padding: 0 max(var(--page-inset), (100% - var(--page-width)) / 2);
  border: 1px solid var(--line);
  border-radius: var(--radius-card);
  background:
    var(--paper-edge),
    radial-gradient(ellipse at 51% 42%, color-mix(in srgb, var(--surface-raised) 42%, transparent), transparent 76%),
    linear-gradient(var(--paper-wash), var(--paper-wash)),
    var(--sheet);
  box-shadow: inset 0 0 38px rgb(34 20 12 / 5%), var(--shadow-card);
}
.library-reading > * { flex-shrink: 0; min-width: 0; }
.library-reading > :has(+ .reading-next) { margin-bottom: 28px; }
.library-reading :deep(.afterthoughts:has(> .write:only-child)) {
  border-top: none;
  padding-top: 0;
}
.reading-header {
  padding-bottom: 14px;
  margin-bottom: 16px;
  border-bottom: 1px solid var(--line);
}
.reading-meta,
.reading-date {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 8px 12px;
}
.reading-meta {
  margin-top: var(--page-inset);
  padding-inline-end: max(0px, 47px - var(--page-inset));
  justify-content: space-between;
}
.reading-date {
  margin: 0;
  color: var(--muted);
  font: var(--type-meta);
}
.reading-header h2 {
  margin: 14px 0 0;
  color: var(--ink);
  font: 600 clamp(23px, 2.25vw, 34px)/1.25 var(--font-serif);
  overflow-wrap: anywhere;
}
.prose,
.reading-note p {
  color: color-mix(in srgb, var(--ink-2) 85%, var(--muted));
  font: 380 var(--reading-font-size)/1.95 var(--font-sans);
  text-wrap: pretty;
  overflow-wrap: anywhere;
}
.prose :deep(p) { margin: 0 0 .9em; }
.prose :deep(p:last-child) { margin-bottom: 0; }
.prose :deep(ul), .prose :deep(ol) { padding-inline-start: 1.5em; }
.prose :deep(ul) { list-style: disc; }
.prose :deep(ol) { list-style: decimal; }
.prose :deep(blockquote) { padding-inline-start: 14px; border-inline-start: 2px solid var(--line-strong); }
.prose :deep(a) { color: var(--accent-deep); text-decoration: underline; }
.prose :deep(pre), .prose :deep(table) { display: block; max-width: 100%; overflow: auto; }
.prose :deep(img) { max-width: 100%; height: auto; }
.reading-note {
  margin-top:24px;
  padding:16px 18px;
  border:1px solid var(--line);
  border-inline-start:3px solid var(--accent);
  border-radius:0 12px 12px 0;
  background:color-mix(in srgb,var(--accent-soft) 24%,var(--surface));
}
.reading-note h3 { font: var(--type-subtitle); }
.reading-note p { margin-top: 6px; white-space: pre-wrap; }
.reading-next {
  display:grid;
  grid-template-columns: 1fr auto 1fr;
  align-items:center;
  gap:6px clamp(8px, 1.5vw, 24px);
  padding-top:16px;
  border-top:1px solid var(--line);
  margin-top:auto;
  margin-bottom:var(--page-inset);
  font:var(--type-meta);
}
.reading-next .quiet-button { padding:4px; background:none; border:none; color:var(--muted); }
.reading-next button:first-child { justify-self: start; }
.reading-next button:last-child { justify-self: end; }
.reading-folio {
  display:inline-flex;
  align-items:center;
  justify-content:center;
  gap:4px;
  min-height:36px;
  grid-column: 2;
  color:var(--accent-deep);
  text-align:center;
}
.reading-folio:is(:focus-visible, :hover) { text-decoration: underline; }
.reading-next button:disabled { opacity:.5; cursor:default; }
@media (max-width:540px), (min-width:721px) and (max-width:880px) {
  .reading-next { gap:4px; font-size:12px; }
  .reading-next button { padding:0; font-size:12px; }
}
@media(max-width:360px) {
  .reading-next { grid-template-columns: 1fr 1fr; }
  .reading-folio { grid-area: 1 / 1 / 2 / -1; justify-self:center; }
}
@media (prefers-reduced-motion:no-preference) {
  :root:not(.reduce-motion) .library-reading { animation:turn-entry .2s var(--ease-out); }
  @keyframes turn-entry { from { opacity:.4; transform:translateY(4px); } }
}
@media (pointer: coarse) {
  .reading-next a, .reading-next .quiet-button { min-height: 44px; }
}
@media (min-width: 721px) and (min-height: 620px) {
  .library-reading {
    container-type: scroll-state;
    scroll-padding-block: 26px;
    outline-offset: -3px;
  }
  /* 补写入口紧随正文，翻篇导航仍然靠近页脚。 */
  .library-reading :deep(.afterthoughts:has(> .write:only-child)) {
    margin-top:0;
    padding-top:16px;
    margin-bottom:16px;
  }
  .library-reading:has(> .reading-photos) {
    --photo-gap: clamp(12px, 2dvh, 20px);
    --page-inset: clamp(18px, 2.8dvh, 32px);
  }
  .library-reading:has(> .reading-photos) .reading-header {
    padding-bottom: 10px;
    margin-bottom: 10px;
  }
  .library-reading:has(> .reading-photos) h2 { margin-top: 6px; }
  .reading-photos + :deep(.afterthoughts) { margin-top: var(--photo-gap); }
  .library-reading:has(> .reading-photos) > :has(+ .reading-next) { margin-bottom: var(--photo-gap); }
  .library-reading:has(> .reading-photos) .reading-next { padding-top: 10px; }
  /* 只在仍有内容的一端柔化纸边，不占用正文高度，也不拦截照片和链接。 */
  .library-reading::before, .library-reading::after {
    position: sticky;
    z-index: 1;
    flex: 0 0 22px;
    pointer-events: none;
    margin-inline: -8px;
    mask-image: linear-gradient(90deg, transparent, black 8px, black calc(100% - 8px), transparent);
  }
  @container scroll-state(scrollable: top) {
    .library-reading::before {
      content: '';
      top: 0;
      margin-bottom: -22px;
      background: linear-gradient(var(--page-edge), transparent);
    }
  }
  @container scroll-state(scrollable: bottom) {
    .library-reading::after {
      content: '';
      bottom: 0;
      margin-top: -22px;
      background: linear-gradient(transparent, var(--page-edge));
    }
  }
}
@media (min-width: 1280px) and (min-height: 620px) and (max-height: 760px) {
  .library-reading:has(> .reading-photos) {
    --photo-gap: 10px;
    --page-inset: 14px;
  }
  .library-reading:has(> .reading-photos) h2 { font-size: 30px; }
  .library-reading:has(> .reading-photos) .reading-next { padding-top: 6px; }
  .library-reading:has(> .reading-photos) :deep(.afterthoughts:has(> .write:only-child)) {
    padding-top: 10px;
    margin-bottom: 10px;
  }
}
</style>
