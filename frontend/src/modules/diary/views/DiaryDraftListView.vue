<script setup lang="ts">
import CollectionEmpty from '@/shared/components/CollectionEmpty.vue'
import { cloudNoteAvailable } from '@/modules/knowledge/api/noteDraft.api'
import { ref } from 'vue'
import { ElMessageBox } from 'element-plus'
import DraftListItem from '@/shared/components/DraftListItem.vue'
import ResourceState from '@/shared/components/ResourceState.vue'
import { useResource } from '@/shared/composables/useResource'
import { cloudDraftLocation } from '@/shared/utils/cloudDraftLocation'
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
  const target = cloudDraftLocation(key, { edit: 'library-edit', create: 'library-new' })
  return { ...target, query: { ...target.query, back: '/manage/diary-drafts' } }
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
    <header class="workspace-heading draft-heading"><h1>日记云草稿</h1>
      <RouterLink v-if="cloudNoteAvailable && auth.user && !auth.user.trial" :to="{ name: 'note-drafts' }">笔记云草稿 →</RouterLink>
    </header>
    <p v-if="notice" role="status">{{ notice }}</p>
    <ResourceState :loading="loading" :error="error" @retry="retry">
      <CollectionEmpty v-if="auth.user?.trial" illustration="cloud" title="体验模式不提供日记云草稿"
        description="登录正式账号后，可在这里查看同步到云端的日记草稿。" />
      <CollectionEmpty v-else-if="!drafts?.length" illustration="cloud" title="暂无日记云草稿" description="同步到云端的日记草稿会显示在这里。" />
      <ul v-else class="draft-list">
        <DraftListItem
          v-for="draft in drafts"
          :key="draft.key"
          :to="draftLocation(draft.key)"
          :title="draft.title || '未命名日记'"
          :record-date="draft.recordDate"
          :updated-at="draft.updatedAt"
          :busy="busy"
          @discard="discard(draft)"
        />
      </ul>
    </ResourceState>
  </section>
</template>
