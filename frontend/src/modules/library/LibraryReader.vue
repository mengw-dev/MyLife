<script setup lang="ts">
import { deletionMessage } from '@/modules/trash/deletionMessage'
import { computed, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessageBox } from 'element-plus'
import { fetchEntry } from '@/modules/timeline/api/timeline.api'
import { useTimelineStore } from '@/modules/timeline/stores/timeline'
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
import { itemKey, type LibraryItem } from './library'
const props = defineProps<{item?: LibraryItem}>()
const emit = defineEmits<{removed:[]}>()
const route=useRoute(), router=useRouter(), timeline=useTimelineStore()
const {data,loading,error,retry} = useResource(async () => props.item ? fetchEntry(props.item.type,props.item.id) : null)
const body = computed(() => renderMarkdown(data.value?.content || ''))
const illustration = computed(() => trialIllustrationUrl(data.value?.illustrationId))
const busy = ref(false)
function openRecordEditor() {
  const row=props.item
  if (!row) return
  const query={...route.query,item:itemKey(row)}
  if (row.type==='diary') void router.push({name:'library-edit',params:{id:row.id},query})
  else void router.push({name:row.type==='study'?'manage-study':'manage-events',query:{edit:row.id,back:router.resolve({name:'library',query}).fullPath}})
}
async function confirmRecordDeletion() {
  const row=props.item
  if (!row || busy.value) return
  try {await ElMessageBox.confirm(deletionMessage((data.value?.title || row.title || '记录')),'删除记录',{type:'warning',confirmButtonText:'删除',cancelButtonText:'取消'})} catch {return}
  busy.value=true
  try {
    await ({diary:diaryApi,study:studyApi,event:eventApi}[row.type]).remove(row.id)
    timeline.invalidateTimelineData()
    await router.replace({name:'library',query:{...route.query,item:undefined,focusDate:undefined}})
    emit('removed')
  } finally {busy.value=false}
}
</script>
<template>
  <ResourceState v-if="item" :loading="loading" :error="error" @retry="retry">
    <article v-if="data" class="library-reading" tabindex="0" :aria-label="data.title || '记录正文'">
      <div class="reading-meta">
        <p class="reading-date">
          <time :datetime="data.date">{{ data.date }}</time>
          <RecordKind :type="item.type" />
          <span v-if="data.date > todayKey()">计划</span>
        </p>
        <RecordActions edit-label="编辑记录" :busy="busy" @edit="openRecordEditor" @remove="confirmRecordDeletion" />
      </div>
      <header class="reading-header">
        <h2>{{ data.title }}</h2>
      </header>
      <div v-if="body" class="prose" v-html="body"></div>
      <section v-if="data.understanding" class="reading-note"><h3>当时的理解</h3><p>{{ data.understanding }}</p></section>
      <section v-if="data.questions" class="reading-note"><h3>还想弄明白</h3><p>{{ data.questions }}</p></section>
      <a
        v-if="illustration"
        class="reading-illustration"
        :href="illustration"
        target="_blank"
        rel="noopener"
        aria-label="查看日记插图原图（新标签页）"
      >
        <AppImage :src="illustration" :alt="data.title + '插图'" ratio="16 / 9" />
      </a>
      <div v-if="data.mediaIds.length" class="photos"><a v-for="id in data.mediaIds" :key="id" :href="mediaUrl(id)" target="_blank" rel="noopener"><img :src="mediaThumbnailUrl(id, 'medium')" alt="查看记录原图" loading="lazy"></a></div>
      <footer><RouterLink :to="{path:'/timeline',query:{center:data.date,scale:'55'}}">在年鉴中查看 ↗</RouterLink></footer>
    </article>
  </ResourceState>
</template>
<style scoped>
.library-reading {
  min-width: 0;
  padding: clamp(20px, 3.2vw, 44px);
  border: 1px solid var(--line);
  border-radius: 24px;
  background: var(--surface);
}
.reading-header {
  padding-bottom: 18px;
  margin-bottom: 20px;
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
  justify-content: space-between;
}
@media (min-width: 721px) and (min-height: 620px) {
  .reading-meta {
    position: sticky;
    top: 0;
    z-index: 1;
    padding-block: 4px;
    background: var(--surface);
  }
}
.reading-date {
  margin: 0;
  color: var(--muted);
  font: var(--type-meta);
}
.reading-header h2 {
  margin: 14px 0 0;
  color: var(--ink);
  font: 600 clamp(30px, 3.2vw, 46px)/1.25 var(--font-serif);
  overflow-wrap: anywhere;
}
.prose,
.reading-note p {
  max-width: 40em;
  color: var(--ink-2);
  font: 400 var(--reading-font-size)/1.9 var(--font-sans);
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
  display: block;
  margin-top: 22px;
  border-radius: var(--radius);
}
.reading-illustration :deep(.app-image) {
  max-height: min(43dvh, 360px);
}
.photos { display:flex; flex-wrap:wrap; align-items:flex-start; gap:12px; margin-top:18px; }
.photos a { max-width:100%; }
.photos img { display:block; max-width:100%; width:260px; height:auto; border-radius:8px; }
.photos a:only-child img { width:360px; }
footer { border-top:1px solid var(--line); margin-top:24px; padding-top:14px; font:var(--type-meta); }
footer a { color:var(--accent-deep); }
</style>
