<script setup lang="ts">
import { computed } from 'vue'

interface DraftText {
  title: string
  content: string
  recordDate?: string
  mediaIds: string[]
}

const props = defineProps<{ local?: DraftText; remote?: DraftText }>()
const copies = computed(() => {
  const { local, remote } = props
  const rows = []
  if (local) rows.push({ name: '本机草稿', draft: local })
  if (remote && (!local || remote.title !== local.title || remote.content !== local.content
      || remote.recordDate !== local.recordDate || remote.mediaIds.join(',') !== local.mediaIds.join(','))) {
    rows.push({ name: '云端草稿', draft: remote })
  }
  return rows
})
</script>

<template>
  <section v-if="copies.length" class="draft-copy" aria-label="保留的草稿">
    <p>原记录暂时无法打开。可先复制草稿文字，或到「最近删除」恢复原记录。不会自行覆盖或发布。</p>
    <details v-for="{ name, draft } in copies" :key="name" open>
      <summary>{{ name }} {{ draft.recordDate }}</summary>
      <input readonly :value="draft.title" :aria-label="name + '标题'">
      <textarea readonly :value="draft.content" :aria-label="name + '正文'" rows="6" />
      <p v-if="draft.mediaIds.length">草稿关联了 {{ draft.mediaIds.length }} 张照片，恢复后请核对照片是否仍在。</p>
    </details>
  </section>
</template>

<style scoped>
.draft-copy { display: grid; gap: 12px; margin-block: 12px; overflow: auto; overflow-wrap: anywhere; }
.draft-copy :is(input, textarea) {
  display: block;
  width: 100%;
  margin-block: 8px;
  color: var(--ink);
  background: var(--surface);
  border: 1px solid var(--line);
  padding: 8px;
  font: var(--type-reading);
}
</style>
