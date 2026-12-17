<script setup lang="ts">
import { computed } from 'vue'

const props = defineProps<{ rows: { type: string }[]; date: string; expanded: boolean }>()
defineEmits<{ toggle: [] }>()
const labels: Record<string, string> = { diary: '日记', study: '学习', event: '事件', media: '照片', note: '笔记' }
const types = computed(() => Array.from(new Set(props.rows.map(row => labels[row.type]))).join(' · '))
</script>

<template>
  <button v-if="rows.length > 1" type="button" class="day-contents" :aria-expanded="expanded"
    :aria-label="(expanded ? '收起' : '展开') + date + ' 本批 ' + rows.length + ' 条，' + types" @click="$emit('toggle')">
    <span class="types">{{ types }}</span><span>{{ rows.length }} 条</span><i aria-hidden="true" />
  </button>
</template>

<style scoped>
button.day-contents {
  display:inline-flex; align-items:center; gap:7px; min-height:36px; margin:0; padding:0 6px; position:relative; z-index:1;
  background:none; border:none; border-radius:6px; color:var(--muted); font:var(--type-meta);
}
.day-contents span { color:var(--accent-deep); white-space:nowrap; }
.day-contents:hover { background:var(--accent-soft); }
i { width:6px; height:6px; border-right:1px solid; border-bottom:1px solid; transform:rotate(45deg); margin-bottom:3px; }
[aria-expanded=true] i { transform:rotate(225deg); margin-bottom:-3px; }
.day-contents .types { color:var(--muted); }
@media(max-width:1000px) {
  .day-contents .types { display:none; }
  button.day-contents { padding-inline:3px; gap:4px; }
}
@media(pointer:coarse) { button.day-contents { min-height:42px; } }
</style>
