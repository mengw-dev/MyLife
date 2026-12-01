<script setup lang="ts">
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
import ResourceState from '@/shared/components/ResourceState.vue'
import { renderMarkdown } from '@/shared/utils/markdown'
import { mediaThumbnailUrl, mediaUrl } from '@/shared/utils/media'
import { todayKey } from '@/shared/utils/date'
import { itemKey, type LibraryItem } from './library'
const props = defineProps<{item?: LibraryItem}>()
const emit = defineEmits<{removed:[]}>()
const route=useRoute(), router=useRouter(), timeline=useTimelineStore()
const {data,loading,error,retry} = useResource(async () => props.item ? fetchEntry(props.item.type,props.item.id) : null)
const body = computed(() => renderMarkdown(data.value?.content || ''))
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
  try {await ElMessageBox.confirm('删除「'+ (data.value?.title || row.title || '记录') +'」后无法恢复。','删除记录',{type:'warning',confirmButtonText:'删除',cancelButtonText:'取消'})} catch {return}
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
      <header><time>{{ data.date }} · <RecordKind :type="item.type" />{{ data.date > todayKey() ? ' · 计划' : '' }}</time>
        <RecordActions edit-label="编辑记录" :busy="busy" @edit="openRecordEditor" @remove="confirmRecordDeletion" />
      </header>
      <h2>{{ data.title }}</h2><div class="prose" v-html="body"></div>
      <section v-if="data.understanding"><h3>当时的理解</h3><p>{{data.understanding}}</p></section>
      <section v-if="data.questions"><h3>还想弄明白</h3><p>{{data.questions}}</p></section>
      <div v-if="data.mediaIds.length" class="photos"><a v-for="id in data.mediaIds" :key="id" :href="mediaUrl(id)" target="_blank" rel="noopener"><img :src="mediaThumbnailUrl(id, 'medium')" alt="查看记录原图" loading="lazy"></a></div>
      <footer><RouterLink :to="{path:'/timeline',query:{center:data.date,scale:'55'}}">在年鉴中查看 ↗</RouterLink></footer>
    </article>
  </ResourceState>
</template>
<style scoped>
@media (min-width:721px) and (min-height:620px) {
  .library-reading > header {
    position:sticky;
    top:0;
    z-index:1;
    padding-block:6px;
    background:var(--surface);
  }
}
.library-reading { padding:clamp(22px,3.4vw,50px); background:var(--surface); border:1px solid var(--line); border-radius:16px; min-width:0; }
header,footer { display:flex; gap:14px; align-items:center; flex-wrap:wrap; color:var(--muted); font-size:14px; }
header time { margin-right:auto; }
h2 { margin:20px 0 24px; font:500 clamp(26px,3vw,40px)/1.38 var(--font-serif); overflow-wrap:anywhere; }
.prose,section p { font:17px/1.9 var(--font-sans); max-width:36em; overflow-wrap:anywhere; }
.prose :deep(p) { margin-bottom:.85em; }
.prose :deep(pre) { overflow:auto; }
.prose :deep(img) { max-width:100%; }
section { margin-top:18px; }
h3 { font:var(--type-subtitle); }
.photos { display:flex; flex-wrap:wrap; align-items:flex-start; gap:12px; margin-top:18px; }
.photos a { max-width:100%; }
.photos img { display:block; max-width:100%; width:260px; height:auto; border-radius:8px; }
.photos a:only-child img { width:360px; }
footer { border-top:1px solid var(--line); margin-top:28px; padding-top:16px; }
footer a { color:var(--accent-deep); }
</style>
