<script setup lang="ts">
import { computed, ref } from 'vue'
import { renderMarkdown } from '@/shared/utils/markdown'

const props = defineProps<{
  disabled?: boolean
  modelValue: string
}>()

const emit = defineEmits<{
  (e: 'update:modelValue', value: string): void
}>()

const previewing = ref(false)
const previewHtml = computed(() => renderMarkdown(props.modelValue || ''))

function onInput(event: Event) {
  emit('update:modelValue', (event.target as HTMLTextAreaElement).value)
}
</script>

<template>
  <div class="md-editor">
    <div class="mode" role="group" aria-label="笔记模式">
      <button type="button" :aria-pressed="!previewing" @click="previewing = false">编辑</button>
      <button type="button" :aria-pressed="previewing" @click="previewing = true">预览</button>
    </div>
    <div v-show="!previewing" class="md-pane">
      <textarea :disabled="props.disabled" aria-label="笔记正文" class="md-textarea" :value="props.modelValue" placeholder="写下笔记内容" @input="onInput" />
    </div>
    <div v-if="previewing" class="md-pane">
      <p v-if="!modelValue.trim()">写下内容后，可以在这里预览排版。</p>
      <div v-else class="md-preview" v-html="previewHtml" />
    </div>
  </div>
</template>

<style scoped>
.md-editor { width: 100%; min-width: 0; }
.mode { display: flex; gap: 24px; border-bottom: 1px solid var(--line); }
.mode button { border: 0; background: transparent; min-height: 40px; color: var(--muted); border-bottom: 2px solid transparent; }
.mode button[aria-pressed="true"] { color: var(--accent-deep); border-color: currentColor; }
.md-textarea, .md-preview {
  display: block;
  width: 100%;
  min-height: clamp(240px, 42dvh, 480px);
  margin-top: 8px;
  border: 0;
  border-radius: var(--radius);
  background: transparent;
  color: var(--ink);
  font: var(--type-reading);
  padding: 12px 6px;
  overflow-wrap: anywhere;
  overflow: auto;
}
.md-textarea { resize: vertical; }
.md-textarea:focus-visible { outline: 1px solid var(--line-strong); }
.md-preview :deep(h1),
.md-preview :deep(h2),
.md-preview :deep(h3) {
  color: var(--ink);
  margin: 12px 0 6px;
}
.md-preview :deep(h1) { font-size: 1.55em; }
.md-preview :deep(h2) { font-size: 1.26em; }
.md-preview :deep(h3) { font-size: 1.1em; }
.md-preview :deep(p) { margin: 6px 0; }
.md-preview :deep(ul),
.md-preview :deep(ol) { padding-left: 20px; margin: 6px 0; }
.md-preview :deep(ul) { list-style:disc; }
.md-preview :deep(ol) { list-style:decimal; }
.md-preview :deep(blockquote) {
  border-left: 3px solid var(--line-strong);
  color: var(--muted);
  padding-left: 10px;
  margin: 8px 0;
}
.md-preview :deep(code) {
  font-family: Consolas, Monaco, monospace;
  font-size: 12.5px;
  background: var(--accent-soft);
  border-radius: 4px;
  padding: 1px 5px;
}
.md-preview :deep(pre) {
  background: var(--bg);
  border: 1px solid var(--line);
  border-radius: var(--radius);
  padding: 10px;
  overflow: auto;
}
.md-preview :deep(pre code) {
  background: none;
  padding: 0;
}
.md-preview :deep(a) { color: var(--accent-deep); }
</style>
