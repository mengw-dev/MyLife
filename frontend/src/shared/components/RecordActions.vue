<script setup lang="ts">
import { ref } from 'vue'
import { ElDropdown, ElDropdownItem, ElDropdownMenu } from 'element-plus'

withDefaults(defineProps<{ collapseEdit?: boolean; menuOnly?: boolean; editLabel?: string; busy?: boolean }>(), { editLabel: '编辑' })
const emit = defineEmits<{ edit: []; remove: [] }>()
const compact = ref(false)

function openMenu(shown: boolean) {
  if (shown) compact.value = window.matchMedia('(max-width: 760px)').matches
}

function choose(action: string) {
  if (action === 'edit') emit('edit')
  if (action === 'remove') emit('remove')
}
</script>

<template>
  <div class="record-actions">
    <button type="button" v-if="!menuOnly" class="edit" :class="{ collapsible: collapseEdit }" :disabled="busy" @click="$emit('edit')">{{ editLabel }}</button>
    <ElDropdown trigger="click" placement="bottom-end" @visible-change="openMenu" @command="choose">
      <button type="button" class="more" :disabled="busy" aria-label="更多记录操作" title="更多操作">⋯</button>
      <template #dropdown><ElDropdownMenu>
        <ElDropdownItem v-if="menuOnly || (collapseEdit && compact)" command="edit">{{ editLabel }}</ElDropdownItem>
        <ElDropdownItem command="remove" class="delete-option">删除</ElDropdownItem>
      </ElDropdownMenu></template>
    </ElDropdown>
  </div>
</template>

<style scoped>
.record-actions { display:inline-flex; flex:none; align-items:center; gap:4px; }
button { min-height:36px; padding:6px 11px; border:1px solid var(--line); border-radius:999px; color:var(--ink-2); background:var(--surface); cursor:pointer; font:500 13px var(--font-sans); }
button:is(:hover,:focus-visible):enabled { background:var(--bg-soft); color:var(--accent-deep); }
button:disabled { opacity:.55; cursor:not-allowed; }
.more { min-width:36px; padding:4px; border-color:transparent; background:transparent; font-size:20px; line-height:1; }
@media (max-width:760px) { .collapsible { display:none; } }
.delete-option { color:var(--danger); }
@media (pointer: coarse) {
  button { min-width: 44px; min-height: 44px; }
  .more { min-width: 44px; }
}
</style>
