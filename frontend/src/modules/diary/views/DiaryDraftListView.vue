<script setup lang="ts">
import CollectionEmpty from '@/shared/components/CollectionEmpty.vue'
import { cloudNoteAvailable } from '@/modules/knowledge/api/noteDraft.api'
import { ref } from 'vue'
import { ElMessageBox } from 'element-plus'
import DraftActions from '@/shared/components/DraftActions.vue'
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
      confirmButtonClass: 'danger-confirm', confirmButtonText: '删除草稿', cancelButtonText: '取消',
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
    <header class="workspace-heading"><h1>日记云草稿</h1>
      <RouterLink v-if="cloudNoteAvailable && auth.user && !auth.user.trial" :to="{ name: 'note-drafts' }">笔记云草稿 →</RouterLink>
    </header>
    <p v-if="notice" role="status">{{ notice }}</p>
    <ResourceState :loading="loading" :error="error" @retry="retry">
      <CollectionEmpty v-if="!drafts?.length" title="暂无日记云草稿" description="同步到云端的日记草稿会显示在这里。" />
      <ul v-else class="draft-list">
        <li v-for="draft in drafts" :key="draft.key">
          <RouterLink :to="draftLocation(draft.key)">
            <span>
              <small>{{ draft.recordDate }}</small>
              <strong>{{ draft.title || '未命名日记' }}</strong>
              <time :datetime="draft.updatedAt">更新于 {{ new Date(draft.updatedAt).toLocaleString('zh-CN', { dateStyle: 'medium', timeStyle: 'short' }) }}</time>
            </span>
            <span>继续写 →</span>
          </RouterLink>
          <DraftActions :busy="busy" @discard="discard(draft)" />
        </li>
      </ul>
    </ResourceState>
  </section>
</template>
