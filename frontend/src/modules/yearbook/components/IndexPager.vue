<script setup lang="ts">
import { computed, ref } from 'vue'
import AppPopover from '@/shared/components/AppPopover.vue'

const props = defineProps<{ page: number; size: number; first: number; end: number; total: number }>()
const emit = defineEmits<{ go: [position: number] }>()
const start = computed(() => (props.page - 1) * props.size + props.first)
const stop = computed(() => (props.page - 1) * props.size + props.end)
const open = ref(false)
const position = ref(1)
function jump() {
  open.value = false
  if (position.value <= start.value || position.value > stop.value) emit('go', position.value - 1)
}
</script>

<template>
  <nav class="index-pager" aria-label="书页分页">
    <button type="button" :disabled="!start" @click="emit('go', start - 1)">‹ 上一页</button>
    <AppPopover v-model="open" title="按序号跳转" :width="264" @update:model-value="position = start + 1">
      <template #trigger><span aria-live="polite">{{ start + 1 }}–{{ stop }} / {{ total }} 条</span> ⌄</template>
      <form @submit.prevent="jump">
        <label>第 <input v-model.number="position" type="number" required min="1" :max="total"> 条</label>
        <button class="primary-link">跳转</button>
      </form>
    </AppPopover>
    <button type="button" :disabled="stop >= total" @click="emit('go', stop)">下一页 ›</button>
  </nav>
</template>

<style scoped>
.index-pager { display:flex; justify-content:space-between; align-items:center; font:var(--type-meta); color:var(--ink-2); }
.index-pager > button, .index-pager :deep(.popover-trigger) {
  padding-inline:6px; min-height:44px; color:inherit; background:none; border:0; border-radius:10px;
}
.index-pager > button:disabled { opacity:.5; }
.index-pager > button:enabled:hover,.index-pager :deep(.popover-trigger:hover) { background:var(--accent-soft); }
form { display:flex; gap:10px; align-items:center; justify-content:space-between; }
input { width:90px; min-height:40px; border:1px solid var(--line); border-radius:8px; background:var(--bg); color:var(--ink); }
@media(max-width:380px) {
  .index-pager { font-size:12px; }
  .index-pager > button, .index-pager :deep(.popover-trigger) { padding-inline:2px; }
}
</style>
