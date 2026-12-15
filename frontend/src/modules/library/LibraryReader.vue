<script setup lang="ts">
import PageCorner from '@/modules/yearbook/components/PageCorner.vue'
import PhotoFlip from '@/modules/yearbook/components/PhotoFlip.vue'
import DiaryAfterthoughts from '@/modules/yearbook/components/DiaryAfterthoughts.vue'
import { elapsedDays } from '@/modules/yearbook/reading'
import AppDialog from '@/shared/components/AppDialog.vue'

import { confirmRecordDeletion } from '@/shared/composables/confirmRecordDeletion'
import { computed, onScopeDispose, ref, watch } from 'vue'
import { useAuthStore } from '@/stores/auth'
import { useRoute, useRouter } from 'vue-router'
import { fetchEntry } from '@/modules/timeline/api/timeline.api'
import { useTimelineStore } from '@/modules/timeline/stores/timeline'
import WeatherLabel from '@/shared/components/WeatherLabel.vue'
import RecordKind from '@/shared/components/RecordKind.vue'
import { diaryApi } from '@/modules/diary/api/diary.api'
import { studyApi } from '@/modules/study/api/study.api'
import { eventApi } from '@/modules/event/api/event.api'
import { useResource } from '@/shared/composables/useResource'
import RecordActions from '@/shared/components/RecordActions.vue'
import AppImage from '@/shared/components/AppImage.vue'
import ResourceState from '@/shared/components/ResourceState.vue'
import { renderMarkdown } from '@/shared/utils/markdown'
import { mediaThumbnailUrl, mediaUrl, trialIllustrationUrl } from '@/shared/utils/media'
import { todayKey } from '@/shared/utils/date'
import { readLibraryTarget, itemKey, type LibraryItem, type LibraryTarget } from './library'
const props = defineProps<{ item?: LibraryTarget; prev?: LibraryItem; next?: LibraryItem; previousPage?: boolean; nextPage?: boolean }>()
const emit = defineEmits<{ previousPage: []; nextPage: [] }>()
const auth = useAuthStore()
const afterthoughts = ref<InstanceType<typeof DiaryAfterthoughts>>()
let active = true
onScopeDispose(() => { active = false })
const route=useRoute(), router=useRouter(), timeline=useTimelineStore()
const target = computed(() => props.item && itemKey(props.item))
const { data, loading, error, retry } = useResource(async () => {
  const row = readLibraryTarget(target.value)
  return row ? fetchEntry(row.type, row.id) : null
})
const body = computed(() => renderMarkdown(data.value?.content || ''))
const illustration = computed(() => trialIllustrationUrl(data.value?.illustrationId))
const busy = ref(false)
const photo = ref<{ src: string; id?: string }>()
watch(target, () => { photo.value = undefined })
function goRecord(row: LibraryItem) {
  void router.push({name:'library', query:{...route.query, item:itemKey(row), focusDate:row.date}})
}
function openRecordEditor() {
  const row=props.item
  if (!row) return
  const query={...route.query,item:itemKey(row)}
  if (row.type==='diary') void router.push({name:'library-edit',params:{id:row.id},query})
  else void router.push({name:row.type==='study'?'manage-study':'manage-events',query:{edit:row.id,back:router.resolve({name:'library',query}).fullPath}})
}
async function deleteSelectedRecord() {
  const row = props.item
  const entry = data.value
  if (!row || !entry || busy.value || afterthoughts.value?.editing || afterthoughts.value?.busy) return
  const generation = auth.generation
  const path = route.fullPath
  const stillSelected = () => active && generation === auth.generation && route.fullPath === path && target.value === itemKey(row)
  try {
    await confirmRecordDeletion(entry.title || '记录', '删除记录')
  } catch {
    return
  }
  if (!stillSelected()) return
  busy.value = true
  try {
    const api = { diary: diaryApi, study: studyApi, event: eventApi }[row.type]
    await api.remove(row.id, entry.version)
    if (generation !== auth.generation) return
    // 切换阅读目标后只刷新目录，不再把用户拉回删除时的页面。
    if (stillSelected()) {
      await router.replace({ name: 'library', query: { ...route.query, item: undefined, focusDate: undefined } })
    }
    if (!active || generation !== auth.generation || route.name !== 'library') return
    timeline.invalidateTimelineData()
  } catch {
    // 请求错误由统一拦截器提示。保留原记录，供用户核对后再决定。
  } finally { busy.value = false }
}
</script>
<template>
  <ResourceState v-if="item" :loading="loading" :error="error" @retry="retry">
    <article v-if="data" class="library-reading library-scroll" tabindex="0" :aria-label="data.title || '记录正文'">
      <PageCorner :key="itemKey(item)" :type="item.type" :id="item.id" />
      <div class="reading-meta">
        <p class="reading-date">
          <time :datetime="data.date">{{ data.date }}</time><span v-if="elapsedDays(data.date)">距今 {{ elapsedDays(data.date) }} 天</span><WeatherLabel v-if="data.weatherCode" :code="data.weatherCode" />
          <RecordKind :type="item.type" />
          <span v-if="data.date > todayKey()">计划</span>
        </p>
        <RecordActions edit-label="编辑记录" :busy="busy || afterthoughts?.editing || afterthoughts?.busy" @edit="openRecordEditor" @remove="deleteSelectedRecord" />
      </div>
      <header class="reading-header">
        <h2>{{ data.title }}</h2>
      </header>
      <div v-if="body" class="prose" v-html="body"></div>
      <section v-if="data.understanding" class="reading-note"><h3>当时的理解</h3><p>{{ data.understanding }}</p></section>
      <section v-if="data.questions" class="reading-note"><h3>还想弄明白</h3><p>{{ data.questions }}</p></section>
      <button
        v-if="illustration"
        class="reading-illustration"
        type="button"
        @click="photo = { src: illustration }"
        aria-label="查看日记插图原图"
      >
        <AppImage :src="illustration" :alt="data.title + '插图'" natural loading="eager" />
      </button>
      <div v-if="data.mediaIds.length" class="photos"><button v-for="id in data.mediaIds" :key="id" type="button" @click="photo = { id, src: mediaUrl(id) }">
        <img :src="mediaThumbnailUrl(id, 'medium')" alt="查看记录原图" loading="lazy">
      </button></div>
      <AppDialog v-if="photo" visible title="记录配图" width="880px" @close="photo = undefined">
        <PhotoFlip :media-id="photo.id" :date="data.date" :caption="data.title || ''" @navigate="photo = undefined">
          <img class="original" :src="photo.src" alt="记录配图原图">
        </PhotoFlip>
        <a :href="photo.src" target="_blank" rel="noopener">新窗口查看原图 ↗</a>
      </AppDialog>
      <DiaryAfterthoughts v-if="item.type === 'diary'" ref="afterthoughts" :key="item.id" :id="item.id" :date="data.date" :disabled="busy" />
      <nav class="reading-next" aria-label="继续读">
        <button v-if="prev" type="button" class="quiet-button" :title="prev.title || prev.date" @click="goRecord(prev)">← 上一篇</button>
        <button v-else-if="previousPage" type="button" class="quiet-button" @click="emit('previousPage')">← 上一篇</button>
        <RouterLink :to="{path:'/timeline',query:{center:data.date,scale:'55'}}">在年鉴中查看 ↗</RouterLink>
        <RouterLink :to="{path:'/timeline/year/' + data.date.slice(0,4) + '/month/' + Number(data.date.slice(5,7))}">查看本月 ↗</RouterLink>
        <button v-if="next" type="button" class="quiet-button" :title="next.title || next.date" @click="goRecord(next)">下一篇 →</button>
        <button v-else-if="nextPage" type="button" class="quiet-button" @click="emit('nextPage')">下一篇 →</button>
      </nav>
    </article>
  </ResourceState>
</template>
<style scoped>

.library-reading {
  --page-inset: clamp(18px, 2.6vw, 36px);
  --page-width: min(720px, 38 * var(--reading-font-size));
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
    linear-gradient(90deg, rgb(40 26 18 / 9%), transparent 2.4%, rgb(255 246 214 / 4%) 3.4%, transparent 7%),
    radial-gradient(ellipse at 51% 42%, color-mix(in srgb, var(--surface-raised) 42%, transparent), transparent 76%),
    linear-gradient(var(--paper-wash), var(--paper-wash)),
    var(--texture), var(--surface);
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
  padding-right: 12px;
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
.reading-illustration {
  --reading-photo-height: min(43dvh, 450px);
  align-self: center;
  max-width: 100%;
  width: fit-content;
  background:transparent;
  padding:0;
  border:0;
  display:block;
  margin-top: 22px;
  border-radius: var(--radius);
}
.reading-illustration, .photos img {
  box-shadow: var(--shadow-panel), 0 8px 20px rgb(30 18 12 / 9%);
}
.reading-illustration:has(.image-fallback) { width: min(100%, 360px); }
.photos { display:grid; grid-template-columns:repeat(auto-fit,minmax(min(100%,190px),1fr)); gap:14px; margin-top:18px; }
.original { max-width:100%; max-height:60dvh; object-fit:contain }
.photos button { border:0; background:none; padding:0; min-width:0; display:grid; place-items:center; }
.photos img { width:auto; max-width:100%; max-height:min(42dvh,360px); object-fit:contain; border-radius:13px; }
.photos button:only-child img { max-height:min(56dvh,560px); }
.reading-next {
  display:grid;
  grid-template-columns: 1fr auto auto 1fr;
  align-items:center;
  gap:6px clamp(12px, 3vw, 48px);
  padding-top:16px;
  border-top:1px solid var(--line);
  margin-top:auto;
  margin-bottom:var(--page-inset);
  font:var(--type-meta);
}
.reading-next .quiet-button { padding:4px; background:none; border:none; color:var(--muted); }
.reading-next button:first-child { justify-self: start; }
.reading-next button:last-child { justify-self: end; }
.reading-next a { display:inline-flex; align-items:center; min-height:36px; }
.reading-next a:first-of-type { grid-column: 2; }
@media (max-width:540px), (min-width:721px) and (max-width:880px) {
  .reading-next { grid-template-columns:1fr 1fr; justify-items:center; column-gap:8px; }
  .reading-next a:first-of-type { grid-column: 1; }
  .reading-next button:first-child { grid-area: 2 / 1; justify-self: center; }
  .reading-next button:last-child { grid-area: 2 / 2; justify-self: center; }
}
@media (pointer: coarse) {
  .reading-next a { min-height: 44px; }
}
@media (min-width: 721px) and (min-height: 620px) {
  .library-reading {
    container-type: scroll-state;
    scroll-padding-block: 26px;
    outline-offset: -3px;
  }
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
</style>
