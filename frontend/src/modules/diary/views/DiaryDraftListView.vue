<script setup lang="ts">
import { ref } from 'vue'
import { ElMessageBox } from 'element-plus'
import ResourceState from '@/shared/components/ResourceState.vue'
import { useResource } from '@/shared/composables/useResource'
import { useAuthStore } from '@/stores/auth'
import { cloudDiaryAvailable, diaryDraftApi, type DiaryDraftSummary } from '../api/diaryDraft.api'

const auth = useAuthStore()
const busy = ref(false)
const notice = ref('')
const { data: drafts, loading, error, retry } = useResource(async () => {
  void auth.generation
  return cloudDiaryAvailable && auth.user && !auth.user.trial ? diaryDraftApi.list() : []
})

function draftLocation(key: string) {
  return key.startsWith('edit.')
    ? { name: 'library-edit', params: { id: key.slice(5) } }
    : { name: 'library-new', query: { draft: key.slice(4) } }
}

async function discard(draft: DiaryDraftSummary) {
  try {
    await ElMessageBox.confirm('删除这份云草稿？如果日记已正式保存，仍可以在年鉴中找到。', '删除草稿', {
      confirmButtonText: '删除草稿', cancelButtonText: '取消',
    })
  } catch { return }
  busy.value = true
  notice.value = ''
  try {
    await diaryDraftApi.discard(draft.key, draft.revision)
    drafts.value = drafts.value?.filter(row => row.key !== draft.key)
  } catch (cause) {
    notice.value = cause instanceof Error ? cause.message : '暂时无法删除草稿。'
    retry()
  } finally {
    busy.value = false
  }
}
</script>

<template>
  <section class="scroll-page">
    <header class="workspace-heading"><h1>日记云草稿</h1></header>
    <p v-if="notice" role="status">{{ notice }}</p>
    <ResourceState :loading="loading" :error="error" @retry="retry">
      <p v-if="!drafts?.length">当前没有同步到云端的日记草稿。</p>
      <ul v-else class="draft-list">
        <li v-for="draft in drafts" :key="draft.key">
          <RouterLink :to="draftLocation(draft.key)">
            <span>{{ draft.title || '未命名日记' }}</span>
            <time :datetime="draft.recordDate">{{ draft.recordDate }}</time>
          </RouterLink>
          <button class="quiet-button" type="button" :disabled="busy" @click="discard(draft)">删除草稿</button>
        </li>
      </ul>
    </ResourceState>
  </section>
</template>

<style scoped>
.draft-list { list-style:none; padding:0; margin:0; display:grid; gap:8px; overflow:auto; }
.draft-list li { display:flex; align-items:center; gap:8px; }
.draft-list a { flex:1; display:flex; flex-wrap:wrap; justify-content:space-between; gap:8px 16px; padding:14px; border:1px solid var(--line); border-radius:12px; background:var(--surface); overflow-wrap:anywhere; min-width:0; }
.draft-list a:is(:hover,:focus-visible) { border-color:var(--accent); }
time { color:var(--muted); white-space:nowrap; }
</style>
