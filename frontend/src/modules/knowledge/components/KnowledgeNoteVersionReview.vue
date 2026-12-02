<script setup lang="ts">
import { ref } from 'vue'
import { knowledgeApi } from '../api/knowledge.api'
import type { FlatCategory } from '../utils/category'
import type { KnowledgeNote } from '@/shared/types/entities'
import AppImage from '@/shared/components/AppImage.vue'
import { mediaThumbnailUrl } from '@/shared/utils/media'

const props = defineProps<{ id: string; categories: FlatCategory[]; disabled: boolean }>()
const emit = defineEmits<{ reviewed: [note: KnowledgeNote]; useSaved: [note: KnowledgeNote] }>()
const latest = ref<KnowledgeNote>()
const loading = ref(false)
const error = ref('')

async function loadSavedNote() {
  loading.value = true
  latest.value = undefined
  error.value = ''
  try {
    latest.value = await knowledgeApi.getNote(props.id)
  } catch (cause) {
    error.value = cause instanceof Error ? cause.message : '读取笔记失败，请重试。'
  } finally {
    loading.value = false
  }
}
</script>

<template>
  <section class="version-review" aria-label="笔记版本冲突">
    <p role="status">笔记已有新版本。请核对已保存的内容，你的编辑仍留在表单里。</p>
    <button type="button" class="quiet-button" :disabled="loading || disabled" @click="loadSavedNote">
      {{ loading ? '正在读取…' : latest ? '重新读取已保存版本' : '查看已保存版本' }}
    </button>
    <p v-if="error" role="alert">{{ error }}</p>
    <template v-if="latest">
      <div class="saved-note" tabindex="0" aria-label="已保存的笔记">
        <h3>{{ latest.title }}</h3>
        <p>分类 · {{ categories.find(category => category.id === latest?.categoryId)?.name ?? latest.categoryId }}</p>
        <pre>{{ latest.contentMarkdown }}</pre>
        <AppImage v-for="id in latest.mediaIds" :key="id" :src="mediaThumbnailUrl(id)" alt="已保存版本的附件" />
      </div>
      <button type="button" class="quiet-button" :disabled="disabled" @click="emit('reviewed', latest)">已核对，继续编辑草稿</button>
      <button type="button" class="quiet-button" :disabled="disabled" @click="emit('useSaved', latest)">放弃草稿，使用已保存版本</button>
    </template>
  </section>
</template>

<style scoped>
.version-review { display: grid; justify-items: start; gap: 8px; margin-bottom: 16px; padding: 12px; border: 1px solid var(--line-strong); border-radius: var(--radius); }
.saved-note { width: 100%; max-height: 32dvh; overflow: auto; padding: 10px; background: var(--bg-soft); overflow-wrap: anywhere; }
.saved-note pre { white-space: pre-wrap; }
.saved-note :deep(img) { max-width: 120px; }
</style>
