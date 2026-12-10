<script setup lang="ts">
import { computed, inject, onScopeDispose, ref } from 'vue'
import { editorPreviewKey } from '../composables/editorPreview'
import type { TimelineEdit } from '../utils/preview'
import TimelinePreview from './TimelinePreview.vue'

const props = defineProps<{ edit: TimelineEdit; inline?: boolean }>()
const rail = inject(editorPreviewKey, null)
const placedInRail = rail && !props.inline
const open = ref(false)
if (rail && placedInRail) {
  const edit = computed(() => props.edit)
  rail.value = edit
  onScopeDispose(() => { if (rail.value === edit) rail.value = null })
}
</script>

<template>
  <details v-if="!placedInRail" @toggle="open = ($event.currentTarget as HTMLDetailsElement).open">
    <summary>年鉴预览</summary>
    <TimelinePreview v-if="open" :edit="edit" />
  </details>
</template>

<style scoped>
details { margin-block:10px; }
summary { cursor:pointer; color:var(--accent-deep); font:var(--type-meta); }
details[open] summary { margin-bottom:8px; }
</style>
