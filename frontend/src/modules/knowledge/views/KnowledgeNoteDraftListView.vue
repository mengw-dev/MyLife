<script setup lang="ts">
import CollectionEmpty from '@/shared/components/CollectionEmpty.vue'
import { cloudDiaryAvailable } from '@/modules/diary/api/diaryDraft.api'
import { computed, ref } from 'vue'
import { ElMessageBox } from 'element-plus'
import { useAuthStore } from '@/stores/auth'
import DraftActions from '@/shared/components/DraftActions.vue'
import ResourceState from '@/shared/components/ResourceState.vue'
import { useResource } from '@/shared/composables/useResource'
import { cloudNoteAvailable, noteDraftApi, type NoteDraftSummary } from '../api/noteDraft.api'

const auth = useAuthStore()
const available = computed(() => cloudNoteAvailable && !!auth.user && !auth.user.trial)
const { data: drafts, error, loading, retry } = useResource(() =>
  available.value ? noteDraftApi.list() : Promise.resolve([]))
const activeKey = ref('')
const message = ref('')

function draftLocation(key: string) {
  return key.startsWith('edit.')
    ? { name: 'manage-note-edit', params: { id: key.slice(5) } }
    : { name: 'manage-note-new', query: { draft: key.slice(4) } }
}

async function discard(draft: NoteDraftSummary) {
  try {
    await ElMessageBox.confirm('删除这份云草稿？已保存的笔记仍可打开。', '删除笔记草稿', {
      confirmButtonText: '删除草稿', cancelButtonText: '取消', confirmButtonClass: 'danger-confirm',
    })
  } catch { return }

  activeKey.value = draft.key
  message.value = ''
  try {
    await noteDraftApi.discard(draft.key, draft.revision)
    drafts.value = drafts.value?.filter(item => item.key !== draft.key)
  } catch (cause) {
    message.value = cause instanceof Error ? cause.message : '暂时无法删除云草稿，请重试。'
    retry()
  } finally {
    activeKey.value = ''
  }
}
</script>

<template>
  <section class="scroll-page">
    <header class="workspace-heading">
      <h1>笔记云草稿</h1>
      <RouterLink v-if="cloudDiaryAvailable && available" :to="{ name: 'diary-drafts' }">日记云草稿 →</RouterLink>
      <RouterLink :to="{ name: 'manage-notes' }">返回知识笔记</RouterLink>
    </header>
    <p v-if="message" role="status">{{ message }}</p>
    <p v-if="!available">当前账号使用本机草稿。</p>
    <ResourceState v-else :loading="loading" :error="error" @retry="retry">
      <CollectionEmpty v-if="!drafts?.length" title="暂无笔记云草稿" description="同步到云端的笔记草稿会显示在这里。" />
      <ul v-else class="draft-list">
        <li v-for="draft in drafts" :key="draft.key">
          <RouterLink :to="draftLocation(draft.key)">
            <span>
              <strong>{{ draft.title || '未命名笔记' }}</strong>
              <time :datetime="draft.updatedAt">更新于 {{ new Date(draft.updatedAt).toLocaleString('zh-CN', { dateStyle: 'medium', timeStyle: 'short' }) }}</time>
            </span>
            <span>继续写 →</span>
          </RouterLink>
          <DraftActions :busy="!!activeKey" @discard="discard(draft)" />
        </li>
      </ul>
    </ResourceState>
  </section>
</template>
