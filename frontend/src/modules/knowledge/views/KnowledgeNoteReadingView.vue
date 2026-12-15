<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { useRoute } from 'vue-router'
import { ElImage } from 'element-plus'
import { knowledgeApi } from '../api/knowledge.api'
import { flatCategories } from '../utils/category'
import MarkdownEditor from '../components/MarkdownEditor.vue'
import { useSearchReturn } from '@/modules/search/composables/useSearchReturn'
import { listOrigin } from '@/shared/composables/useListVisit'
import type { KnowledgeNote } from '@/shared/types/entities'
import { PATHS } from '@/shared/constants/paths'
import { timestampDate } from '@/shared/utils/date'
import { mediaThumbnailUrl, mediaUrl } from '@/shared/utils/media'
import ResourceState from '@/shared/components/ResourceState.vue'

const route = useRoute()
const id = String(route.params.id)
const searchReturn = useSearchReturn()
const fromList = listOrigin(route.query.fromList, PATHS.knowledgeNotes)
const editTarget = { path: PATHS.noteEdit(id), query: {
  read: '1', fromSearch: route.query.fromSearch, fromList: route.query.fromList,
} }
const note = ref<KnowledgeNote>()
const images = computed(() => note.value?.mediaIds.map(mid => mediaUrl(mid)) ?? [])
// 标题在封头已展示。只合并完全相同的首行一级标题，不省略其他正文。
const body = computed(() => {
  const markdown = note.value?.contentMarkdown || ''
  const first = /^#\s+([^\r\n]+)\r?\n/.exec(markdown)
  return first && first[1].trim() === note.value?.title.trim() ? markdown.slice(first[0].length) : markdown
})
const category = ref('')
const loading = ref(true)
const error = ref('')

async function load() {
  loading.value = true
  error.value = ''
  try {
    const [record, categories] = await Promise.all([
      knowledgeApi.getNote(id), knowledgeApi.getCategoryTree().catch(() => null),
    ])
    note.value = record
    category.value = categories
      ? flatCategories(categories).find(item => item.id === record.categoryId)?.name || '未分类'
      : '分类暂不可用'
  } catch {
    error.value = '暂时无法读取这篇笔记'
  } finally {
    loading.value = false
  }
}
onMounted(load)
</script>

<template>
  <section class="app-page note-reading">
    <nav>
      <RouterLink :to="searchReturn ?? fromList ?? PATHS.knowledgeNotes">← {{ searchReturn ? '返回搜索结果' : '返回知识笔记' }}</RouterLink>
      <RouterLink v-if="note" class="quiet-button" :to="editTarget">编辑笔记</RouterLink>
    </nav>
    <ResourceState :loading="loading" :error="error" label="正在读取笔记…" @retry="load">
      <article v-if="note">
        <p>{{ category }}　·　{{ timestampDate(note.updatedAt) }}</p>
        <h1>{{ note.title }}</h1>
        <MarkdownEditor v-if="body.trim()" read-only previewing :model-value="body" />
        <div v-if="images.length" class="pictures">
          <ElImage v-for="(mid, i) in note.mediaIds" :key="mid" :src="mediaThumbnailUrl(mid, 'medium')" fit="contain"
            alt="笔记配图" preview-teleported :preview-src-list="images" :initial-index="i"
            role="button" tabindex="0" @keydown.enter.prevent="($event.currentTarget as HTMLElement).querySelector('img')?.click()" />
        </div>
      </article>
    </ResourceState>
  </section>
</template>

<style scoped>
.note-reading { width:100%; max-width:860px; overflow-wrap:anywhere; }
nav { display:flex; flex-wrap:wrap; gap:10px; justify-content:space-between; align-items:center; margin-bottom:20px; color:var(--accent-deep); }
nav a { min-height:44px; display:inline-flex; align-items:center; }
article { padding:clamp(18px,4vw,48px); border-radius:var(--radius-card); background:var(--surface); border:1px solid var(--line); }
article > p { color:var(--muted); font:var(--type-meta); }
h1 { font:600 clamp(25px,3vw,34px)/1.45 var(--font-serif); margin:14px 0 10px; }
article :deep(.md-preview) { min-height:0; padding-inline:0; }
.pictures { display:grid; gap:14px; margin-top:15px; }
.pictures :deep(img) { max-height:62dvh; }
</style>
