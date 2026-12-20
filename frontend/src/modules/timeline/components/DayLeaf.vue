<script setup lang="ts">
import { computed, onMounted, onScopeDispose, ref, watch } from 'vue'
import { EditPen, Picture } from '@element-plus/icons-vue'
import AppDialog from '@/shared/components/AppDialog.vue'
import ResourceState from '@/shared/components/ResourceState.vue'
import AppImage from '@/shared/components/AppImage.vue'
import RecordKind from '@/shared/components/RecordKind.vue'
import WeatherLabel from '@/shared/components/WeatherLabel.vue'
import { hasUnsavedChanges } from '@/shared/composables/useUnsavedGuard'
import { useResource } from '@/shared/composables/useResource'
import { renderMarkdown } from '@/shared/utils/markdown'
import { mediaThumbnailUrl, mediaUrl, trialIllustrationUrl } from '@/shared/utils/media'
import PageCorner from '@/modules/yearbook/components/PageCorner.vue'
import PhotoFlip from '@/modules/yearbook/components/PhotoFlip.vue'
import DiaryAfterthoughts from '@/modules/yearbook/components/DiaryAfterthoughts.vue'
import type { useBookmarks } from '@/modules/yearbook/reading'
import { ENTRY_LABELS, type TimelineEntrySummary } from '../types/timeline'
import { fetchEntry } from '../api/timeline.api'
import { focusKey } from '../utils/dayBook'

const props = defineProps<{
  row: TimelineEntrySummary
  bookmarks: ReturnType<typeof useBookmarks>
  singleLink: { path: string; query: Record<string, string> }
  book: boolean
  simple: boolean
  focused: boolean
  preload: boolean
}>()
defineEmits<{ edit: []; remember: []; reload: [] }>()
const leaf = ref<HTMLElement>()
// 先展开前两篇，单页和双页切换时都能在第一次翻页前算出它们的续页。
const nearby = ref(props.focused || (props.book && props.preload))
watch(() => props.focused, focused => { if (focused) nearby.value = true })
const later = ref<InstanceType<typeof DiaryAfterthoughts>>()
let observer: IntersectionObserver | undefined

// 一天有很多篇时，仅请求目标和视口附近的记录。展开后一直保留，避免丢失正在写的「后来」。
onMounted(() => {
  if (nearby.value) return
  if (!leaf.value || !window.IntersectionObserver) { nearby.value = true; return }
  observer = new IntersectionObserver(entries => {
    if (!entries.some(item => item.isIntersecting)) return
    nearby.value = true
    observer?.disconnect()
  }, { rootMargin: '240px' })
  observer.observe(leaf.value)
})
onScopeDispose(() => observer?.disconnect())
const { data, loading, error, retry } = useResource(async () => {
  if (!nearby.value) return
  return fetchEntry(props.row.type, props.row.id)
})
const body = computed(() => renderMarkdown(data.value?.content ?? ''))
const substantialProse = computed(() => {
  const record = data.value
  return (record?.content.length ?? 0) + (record?.understanding?.length ?? 0) + (record?.questions?.length ?? 0) > 250
})
const title = computed(() => data.value?.title || props.row.title || ENTRY_LABELS[props.row.type])
const images = computed(() => {
  const record = data.value
  if (!record) return []
  const list: { src: string; thumb: string; id?: string }[] = []
  const original = trialIllustrationUrl(record.illustrationId)
  if (original) list.push({ src: original, thumb: trialIllustrationUrl(record.illustrationId, 'medium') || original })
  for (const id of record.mediaIds ?? []) list.push({ id, src: mediaUrl(id), thumb: mediaThumbnailUrl(id, 'medium') })
  return list
})
const photo = ref<(typeof images.value)[number]>()
</script>

<template>
  <article ref="leaf" :data-printing="(!nearby || loading) || undefined" :data-reading-id="focusKey(row)" tabindex="-1" class="day-leaf" :class="{ focused, book, simple, 'with-album': data && data.date === row.date && images.length }">
    <header>
      <RecordKind :type="row.type" />
      <WeatherLabel v-if="data?.weatherCode" :code="data.weatherCode" />
      <button class="edit" type="button" :disabled="later?.editing || later?.busy || hasUnsavedChanges()" :aria-label="'编辑' + title" @click="$emit('edit')">
        <EditPen v-if="book" aria-hidden="true" width="16" height="16" />编辑
      </button>
      <PageCorner inline :type="row.type" :id="row.id" :bookmarks="bookmarks" />
    </header>
    <h2>
      <template v-if="row.type === 'diary'">{{ title }}</template>
      <RouterLink v-else :to="singleLink" :aria-label="'查看单篇：' + title" @click="$emit('remember')">{{ title }} <small aria-hidden="true">↗</small></RouterLink>
    </h2>
    <ResourceState v-if="nearby || focused" :loading="loading" :error="error" label="正在展开全文…" @retry="retry">
      <template v-if="data && data.date === row.date">
        <div class="spread-content" :class="{ illustrated: images.length > 0, 'long-prose': substantialProse }">
          <div class="prose">
            <div v-if="body" class="text" v-html="body" />
            <section v-if="data.understanding"><h3>当时的理解</h3><p>{{ data.understanding }}</p></section>
            <section v-if="data.questions"><h3>还想弄明白</h3><p>{{ data.questions }}</p></section>
          </div>
          <div v-if="images.length" class="album" :class="{ 'single-print': images.length === 1 }">
            <button v-for="(image, i) in images" :key="image.src" type="button" :aria-label="'查看原图 ' + (i + 1)" @click="photo = image">
              <AppImage natural :loading="book ? 'eager' : 'lazy'" :src="image.thumb" :alt="title + ' 配图 ' + (i + 1)" />
            </button>
          </div>
        </div>
        <DiaryAfterthoughts v-if="row.type === 'diary'" ref="later" :id="row.id" :date="data.date" />
      </template>
      <button v-else class="quiet-button" type="button" :disabled="hasUnsavedChanges()" @click="$emit('reload')">记录已变动，重新定位</button>
    </ResourceState>
    <p v-else class="waiting">展开全文…</p>
    <AppDialog v-if="photo" :icon="Picture" visible title="记录配图" width="880px" @close="photo = undefined">
      <PhotoFlip :media-id="photo.id" :date="row.date" :caption="title" @navigate="photo = undefined">
        <img :src="photo.src" alt="记录配图原图" class="full-photo">
      </PhotoFlip>
    </AppDialog>
  </article>
</template>

<style scoped>
.day-leaf { position:relative; padding:18px 0 30px; overflow-wrap:anywhere; scroll-margin:18px; }
.day-leaf + .day-leaf { padding-top:24px; border-top:1px solid var(--line); }
.day-leaf.focused h2::before { content:''; position:absolute; left:-14px; height:1.4em; width:3px; background:var(--warm); }
.day-leaf header { display:flex; gap:12px; align-items:center; flex-wrap:wrap; padding-right:0; }
.day-leaf header .edit { min-height:40px; padding-inline:8px; margin-left:auto; font:var(--type-meta); color:var(--muted); border:0; background:none; }
.day-leaf.book header .edit {
  display:inline-flex; align-items:center; justify-content:center; gap:5px; padding-inline:12px;
  border:1px solid var(--line-strong); border-radius:24px; color:var(--accent-deep);
  background:color-mix(in srgb,var(--accent) 8%,transparent); font-weight:600;
}
.day-leaf.book header .edit:enabled:is(:hover,:focus-visible) {
  background:var(--accent); color:var(--on-accent); border-color:var(--accent);
}
@media (pointer:coarse) { .day-leaf.book header .edit { min-height:44px; } }
@media (max-width:420px) {
  .day-leaf.book header { gap:6px; }
  .day-leaf.book header .edit { padding-inline:8px; }
}
.day-leaf header button:hover, .day-leaf a:hover { color:var(--accent-deep); }
.day-leaf h2 { margin:6px 0 18px; font:600 clamp(22px,2.15vw,30px)/1.48 var(--font-serif); text-wrap:pretty; }
.day-leaf h2 a { color:inherit; }
.day-leaf h2 small { font:16px var(--font-sans); color:var(--warm); }
.waiting { min-height:96px; color:var(--muted); }
.prose { min-width:0; font:var(--type-reading); text-wrap:pretty; }
.text :deep(:is(p,ul,ol,blockquote)) { margin:0 0 1em; }
.text :deep(:is(ul,ol)) { list-style:disc; padding-left:1.4em; }
.text :deep(ol) { list-style:decimal; }
.text :deep(blockquote) { padding-inline-start:1em; border-left:2px solid var(--warm); color:var(--ink-2); }
.text :deep(a) { text-decoration:underline; color:var(--accent-deep); }
.text :deep(:is(pre,table)) { display:block; max-width:100%; overflow:auto; break-inside:avoid; }
.text :deep(:is(h1,h2,h3)) { font:var(--type-subtitle); margin-bottom:8px; break-after:avoid; }
.prose section { margin-top:15px; }
.prose h3 { font:var(--type-subtitle); color:var(--warm); break-after:avoid; }
.prose p { white-space:pre-wrap; }
.album { display:grid; grid-template-columns:repeat(2,minmax(0,1fr)); align-content:start; gap:14px; min-width:0; }
.album button { padding:5px; background:var(--surface); border:1px solid var(--line); box-shadow:0 4px 12px #21180b14; }
.album button:first-child:nth-last-child(odd) { grid-column:1/-1; }
.album :deep(.natural img) { border-radius:2px; }
.album .app-image { width:100%; }
.album.single-print { grid-template-columns:minmax(0,1fr); }
.full-photo { width:100%; max-height:70dvh; object-fit:contain; }
.day-leaf :deep(.afterthoughts) { padding-left:16px; border-left:2px solid var(--line-strong); border-top:none; }
@media(min-width:900px) {
  .day-leaf header, .day-leaf h2 { width:calc(50% - var(--gutter) / 2); }
  .day-leaf header { padding-right:0; }
  .with-album {
    display:grid; grid-template-columns:repeat(2,minmax(0,1fr)); grid-template-rows:auto auto auto minmax(0,1fr);
    column-gap:var(--gutter);
  }
  .with-album header,.with-album h2 { grid-column:1; width:auto; align-self:start; min-width:0; }
  .with-album header { grid-row:1; }
  .with-album h2 { grid-row:2; }
  .with-album .spread-content { display:contents; }
  .with-album .prose { grid-column:1; grid-row:3; align-self:start; }
  .with-album .album {
    grid-column:2; grid-row:1 / span 4; align-self:start;
    --reading-photo-height:clamp(126px,26dvh,245px);
    margin-block:10px 5px;
    justify-items:center;
  }
  .illustrated .single-print {
    --reading-photo-height:clamp(144px,calc(100cqh - 208px),390px);
    grid-row:1 / span 4;
  }
  .album button { max-width:100%; }
  .day-leaf { padding-block:10px 12px; }
  .day-leaf h2 { margin-bottom:12px; }
  .day-leaf :deep(.afterthoughts) { margin-top:6px; padding:0; border:0; }
  .day-leaf :deep(.afterthoughts:has(article)) { margin-top:18px; }
  .spread-content:not(.illustrated) .prose { width:calc(50% - var(--gutter) / 2); }
  .long-prose:not(.illustrated) .prose { width:auto; columns:2; column-gap:var(--gutter); }
  .day-leaf :deep(.afterthoughts) { width:calc(50% - var(--gutter) / 2); margin-right:auto; }
  .with-album :deep(.afterthoughts) { grid-column:1; grid-row:4; align-self:start; width:100%; }
  .paired .day-leaf header, .paired .day-leaf h2, .paired .day-leaf .prose,
  .paired .day-leaf :deep(.afterthoughts) { width:100%; }
  .paired .day-leaf { display:block; border:0; padding-top:10px; min-width:0; }
  .paired .day-leaf .prose { columns:auto; }
  .paired .day-leaf .spread-content { display:block; }
  .paired .day-leaf .album { --reading-photo-height:clamp(108px,calc(100cqh - 370px),240px); }
  .paired .day-leaf .album { margin-block:6px 0; }
  .paired .day-leaf .text :deep(p:last-child) { margin-bottom:0; }
}
.day-leaf.simple { display:block; }
.day-leaf.simple :is(header,h2,.spread-content .prose), .day-leaf.simple :deep(.afterthoughts) { width:100%; columns:auto; }
.day-leaf.simple .spread-content { display:block; }
.day-leaf.simple .album { max-width:620px; margin:16px auto; --reading-photo-height:40dvh; }

/* 短文将补写入口推到页底，长文保留自然高度。 */
@media(min-width:681px) and (min-height:620px) {
  .day-leaf:not(.with-album), .day-leaf.simple { display:flex; flex-direction:column; }
  .day-leaf :deep(.afterthoughts) { display:flex; flex-direction:column; flex:1; }
  .day-leaf :deep(.afterthoughts > .write) { align-self:flex-start; margin-top:auto; }
}
@media(min-width:900px) and (min-height:620px) {
  .paired .day-leaf { display:flex; flex-direction:column; }
  .with-album :deep(.afterthoughts) { align-self:stretch; }
}

/* 单栏里先给正文、补写留足空间，照片按剩余高度等比缩放。 */
@media(min-width:681px) and (min-height:620px) {
  .single .day-leaf.simple .spread-content:has(.single-print),
  .paired .day-leaf .spread-content:has(.single-print) { display:contents; }
  :is(.single .day-leaf.simple, .paired .day-leaf) .album.single-print {
    flex:1 0 110px; container-type:size; justify-items:center;
    width:100%; margin:6px auto; align-content:center;
  }
  :is(.single .day-leaf.simple, .paired .day-leaf) .single-print button {
    --reading-photo-height:clamp(92px,calc(100cqh - 12px),400px); max-width:100%;
  }
  :is(.single .day-leaf.simple, .paired .day-leaf):has(.single-print) :deep(.afterthoughts) {
    flex:none; margin-top:6px; padding:0; border:0;
  }
  .single .day-leaf.simple .prose :deep(p:last-child) { margin-bottom:0; }
}

/* 续页由外层统一分栏，解除短篇的网格和嵌套分栏，正文可跨页，照片和工具栏整块移动。 */
.day-window[data-paginated] .day-leaf.book {
  display:block; position:static; padding:6px 0 0; border:0; break-before:column;
}
.day-window[data-paginated] .day-leaf.focused h2 { position:relative; }
.day-window[data-paginated] .day-leaf.book:first-child { break-before:auto; }
.day-window[data-paginated] .day-leaf.book :is(header,h2) { width:auto; break-after:avoid; }
.day-window[data-paginated] .day-leaf.book header { break-inside:avoid; }
.day-window[data-paginated] .day-leaf.book .spread-content { display:contents; }
.day-window[data-paginated] .day-leaf.book .spread-content .prose {
  width:auto; columns:auto; orphans:2; widows:2;
}
.day-window[data-paginated] .text :deep(:is(pre,table)) { overflow:visible; break-inside:auto; white-space:pre-wrap; }
.day-window[data-paginated] .text :deep(table) { display:table; width:100%; table-layout:fixed; }
.day-window[data-paginated] .day-leaf.book :deep(.afterthoughts) { display:block; width:auto; }
.day-window[data-paginated] .day-leaf.book .album {
  display:block; container-type:normal; width:auto; margin:8px auto;
}
.day-window[data-paginated] .day-leaf.book .album button {
  display:block; width:fit-content; max-width:100%; margin:0 auto 10px; break-inside:avoid;
  --reading-photo-height:min(360px, calc(var(--leaf-height) * .45 - 12px));
}
.day-window[data-paginated] .day-leaf.book .album.single-print { break-inside:avoid; break-after:avoid; }
.day-window[data-paginated] .day-leaf.book .album.single-print button {
  --reading-photo-height:min(390px, calc(var(--leaf-height) - 128px));
}

.day-window[data-paginated] .day-leaf.book :deep(.afterthoughts:not(:has(article))) {
  break-before:avoid; padding:0; border:0; margin-top:6px;
}
.day-window[data-paginated] .day-leaf.book .album :deep(.natural) { max-height:var(--reading-photo-height); }
@media(max-width:680px) {
  .day-leaf.book.simple :deep(.afterthoughts:not(:has(article))) { padding:0; border:0; margin-top:6px; }
  .day-leaf.book.simple .album { margin-block:6px; }
  .day-leaf.book.simple .text :deep(p:last-child) { margin-bottom:6px; }
  .day-leaf.book.simple h2 { margin-bottom:10px; }
}
</style>
