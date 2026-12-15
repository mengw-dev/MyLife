<script setup lang="ts">
import { PATHS } from '@/shared/constants/paths'
import { listOrigin } from '@/shared/composables/useListVisit'
import PageCorner from '@/modules/yearbook/components/PageCorner.vue'
import PhotoFlip from '@/modules/yearbook/components/PhotoFlip.vue'
import DiaryAfterthoughts from '@/modules/yearbook/components/DiaryAfterthoughts.vue'
import { elapsedDays } from '@/modules/yearbook/reading'
import { Picture } from '@element-plus/icons-vue'
import { computed, defineAsyncComponent, nextTick, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import AppDialog from '@/shared/components/AppDialog.vue'
import ResourceState from '@/shared/components/ResourceState.vue'
import AppImage from '@/shared/components/AppImage.vue'
import { renderMarkdown } from '@/shared/utils/markdown'
import { mediaUrl, trialIllustrationUrl } from '@/shared/utils/media'
import ReadingNavigation from '../components/ReadingNavigation.vue'
import { useTimeline } from '../composables/useTimeline'
import WeatherLabel from '@/shared/components/WeatherLabel.vue'
import RecordKind from '@/shared/components/RecordKind.vue'
import { ENTRY_LABELS, ENTRY_TYPES, type EntryType } from '../types/timeline'
import { useSearchReturn } from '@/modules/search/composables/useSearchReturn'
import { useTimelineStore } from '../stores/timeline'
import { useAuthStore } from '@/stores/auth'
import { cloudDiaryAvailable } from '@/modules/diary/api/diaryDraft.api'

const route = useRoute()
const router = useRouter()
const auth = useAuthStore()
const timeline = useTimeline()
const store = useTimelineStore()
const searchReturn = useSearchReturn()
const DayRecordDialog = defineAsyncComponent(() => import('../components/DayRecordDialog.vue'))
const editing = ref(false)
const afterthoughts = ref<InstanceType<typeof DiaryAfterthoughts>>()
const saved = ref(false)
let restoreScroll: number | undefined
const type = String(route.params.type) as EntryType
const date = String(route.params.date)
const id = String(route.params.id)
const { data, error, loading, retry } = timeline.load(async () => {
  if (!ENTRY_TYPES.includes(type)) throw new Error('找不到这种记录')
  return timeline.entry(type, id)
})
const html = computed(() => renderMarkdown(data.value?.content ?? ''))
const illustration = computed(() => trialIllustrationUrl(data.value?.illustrationId))
const displayedDate = computed(() => data.value?.date ?? date)
const dayLabel = computed(() => `${Number(displayedDate.value.slice(5,7))}月${Number(displayedDate.value.slice(8))}日`)
const sources = {
  diary: [PATHS.diaries, '查找日记'],
  study: [PATHS.studyRecords, '学习记录'],
  event: [PATHS.events, '重要事件'],
} as const
const list = computed(() => ENTRY_TYPES.includes(type) ? listOrigin(route.query.fromList, sources[type][0]) : undefined)
const day = computed(() => listOrigin(route.query.fromDay, PATHS.timelineDay(displayedDate.value)))
const openPhoto = ref(false)
const photo = ref('')
const photoId = ref<string>()
function showPhoto(src: string, id?: string) {
  photoId.value = id
  photo.value = src
  openPhoto.value = true
}

function editEntry() {
  if (type === 'diary' && cloudDiaryAvailable && auth.user && !auth.user.trial) {
    void router.push({ name: 'manage-diary-edit', params: { id }, query: { back: route.fullPath } })
    return
  }
  editing.value = true
}

async function onSaved(entry: { id: string; date: string; type: EntryType }) {
  editing.value = false
  const currentPath = route.path
  if (entry.date !== date) {
    await nextTick()
    if (route.path === currentPath) {
      await router.replace(timeline.href(`/day/${entry.date}/${entry.type}/${encodeURIComponent(entry.id)}`, route.query))
    }
  } else {
    restoreScroll = window.scrollY
  }
  saved.value = true
  store.invalidateTimelineData()
}

watch(loading, async busy => {
  if (busy || restoreScroll === undefined) return
  await nextTick()
  window.scrollTo({ top: restoreScroll })
  restoreScroll = undefined
})
</script>

<template>
  <div class="app-page reading-page">
    <ReadingNavigation :date="displayedDate" single>
      <RouterLink v-if="searchReturn" class="back-link" :to="searchReturn">← 返回搜索结果</RouterLink>
      <RouterLink v-else-if="list" class="back-link" :to="list">← 返回{{ sources[type][1] }}</RouterLink>
      <RouterLink v-else class="back-link" :to="day ?? timeline.dayLink(displayedDate)">← 返回 {{ dayLabel }}</RouterLink>
    </ReadingNavigation>
    <p v-if="saved" class="save-notice" role="status">修改已保存。</p>
    <ResourceState :loading="loading" :error="error" label="正在读取这一页…" @retry="retry">
      <article v-if="data" class="reading-sheet">
        <PageCorner :type="type" :id="id" />
        <div class="reading-meta"><p class="entry-kind"><RecordKind :type="type" /><time :datetime="data.date">{{ data.date }}</time><span v-if="elapsedDays(data.date)">距今 {{ elapsedDays(data.date) }} 天</span><WeatherLabel v-if="data.weatherCode" :code="data.weatherCode" /></p>
        <button type="button" class="quiet-button" :disabled="afterthoughts?.editing || afterthoughts?.busy" @click="editEntry">
            编辑{{ type === 'diary' ? '日记' : ENTRY_LABELS[type] }}
          </button>
        </div>
        <h1 class="folio-title">{{ data.title }}</h1>
        <button v-if="type === 'event' && data.mediaIds?.[0]" type="button" class="reading-photo lead-photo"
          aria-label="查看首张原图" @click="showPhoto(mediaUrl(data.mediaIds[0]), data.mediaIds[0])">
          <AppImage natural :src="timeline.cover(data.mediaIds[0], 'medium')" alt="事件首图" />
        </button>
        <div v-if="data.content" class="reading-text" v-html="html" />
        <section v-if="data.understanding" class="reading-note"><h2>当时的理解</h2><p>{{ data.understanding }}</p></section>
        <section v-if="data.questions" class="reading-note"><h2>还想弄明白</h2><p>{{ data.questions }}</p></section>
        <button v-if="illustration" type="button" class="reading-illustration" aria-label="查看日记插图" @click="showPhoto(illustration)">
          <AppImage natural :src="trialIllustrationUrl(data.illustrationId, 'medium')" :alt="data.title + '插图'" ratio="3 / 2" />
        </button>
        <div v-if="data.mediaIds.length > (type === 'event' ? 1 : 0)" class="reading-photos">
          <template v-for="media in data.mediaIds.slice(type === 'event' ? 1 : 0)" :key="media">
            <button class="reading-photo" type="button" aria-label="查看原图" @click="showPhoto(mediaUrl(media), media)">
              <AppImage natural :src="timeline.cover(media, data.mediaIds.length <= 2 ? 'medium' : 'small')" alt="这条记录的照片" />
            </button>
          </template>
        </div>

      <DiaryAfterthoughts v-if="type === 'diary'" ref="afterthoughts" :id="id" :date="data.date" />
      </article>
    </ResourceState>
    <DayRecordDialog v-if="editing" :type="type" :date="displayedDate" :record-id="id" :day-label="dayLabel"
      @close="editing = false" @saved="onSaved" @recheck="store.invalidateTimelineData()" />
    <AppDialog :icon="Picture" :visible="openPhoto" title="记录配图" width="880px" @close="openPhoto = false">
      <PhotoFlip v-if="openPhoto" :media-id="photoId" :date="displayedDate" :caption="data?.title || ''" @navigate="openPhoto = false">
        <img :src="photo" alt="记录配图原图" class="full-photo">
      </PhotoFlip>
    </AppDialog>
  </div>
</template>

<style scoped>
.reading-meta { padding-right:18px }
.reading-page { width:100%; max-width:860px; }
.reading-sheet { position:relative; border:1px solid var(--line); border-radius:24px; background:var(--surface); padding:clamp(20px,3.6vw,44px); overflow-wrap:anywhere; }
.reading-sheet::before { content:''; position:absolute; top:0; left:clamp(20px,3.6vw,44px); width:46px; height:3px; border-radius:0 0 3px 3px; background:var(--accent); }
.reading-folio { display:block; margin-bottom:18px; color:var(--warm); font:600 9px/1.5 var(--font-sans); letter-spacing:.17em; }
.reading-text { font:var(--type-reading); max-width:38em; }
.reading-text :deep(p), .reading-text :deep(ul), .reading-text :deep(ol), .reading-text :deep(blockquote) { margin: 0 0 1em; }
.reading-text :deep(ul) { list-style: disc; padding-inline-start: 1.4em; }
.reading-text :deep(ol) { list-style: decimal; padding-inline-start: 1.4em; }
.reading-text :deep(blockquote) { border-inline-start: 2px solid var(--accent); padding-inline-start: 14px; color: var(--muted); }
.reading-text :deep(a) { color: var(--accent-deep); text-decoration: underline; }
.reading-text :deep(pre), .reading-text :deep(table) { max-width: 100%; overflow: auto; display: block; }
.reading-note { margin-top: 20px; }
.reading-note h2 { font:var(--type-subtitle); }
.reading-note p { font: var(--type-reading); white-space: pre-wrap; margin-top: 5px; color: var(--ink-2); }
.reading-illustration {
  display: block;
  width: 100%;

  padding: 0;
  margin: 8px 0 20px;
  border: 0;
  border-radius: 12px;
  background: var(--surface);
  overflow: hidden;
}
.reading-photos { display: grid; grid-template-columns: repeat(auto-fit, minmax(min(100%,175px), 1fr)); gap: 10px; margin: 20px 0; }
.reading-photo { border: 0; background: none; padding: 0; min-width: 0; }
.reading-photo:not(:only-child) { --reading-photo-height: min(42dvh,360px); }
.full-photo { max-height: 70dvh; width: 100%; object-fit: contain; }
.reading-meta { display:flex; align-items:center; justify-content:space-between; flex-wrap:wrap; gap:8px; }
.save-notice { color:var(--accent-deep); margin-bottom:10px; }
.entry-kind { display:flex; align-items:center; flex-wrap:wrap; gap:10px; font:13px/1.5 var(--font-sans); color:var(--muted); }
.reading-note { margin-top:26px; padding:18px 20px; border:1px solid var(--line); border-inline-start:3px solid var(--accent); border-radius:0 12px 12px 0; background:color-mix(in srgb,var(--accent-soft) 28%,var(--surface)); }
.reading-photo.lead-photo { display:block; width:100%; margin:0 auto 24px; --reading-photo-height:min(56dvh,560px); }
.reading-photo:only-child { width:100%; }
.reading-sheet .folio-title { max-width:19em; margin:18px 0 22px; font-weight:600; font-size:clamp(28px,3.4vw,40px); }
@media (max-width:560px) { .reading-sheet { padding:24px 20px; border-radius:20px; } .reading-sheet::before { left:20px; } }
</style>
