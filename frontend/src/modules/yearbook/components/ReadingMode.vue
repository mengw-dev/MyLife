<script setup lang="ts">
defineProps<{ modelValue: boolean; classic: string; book: string }>()
defineEmits<{ 'update:modelValue': [value: boolean] }>()
</script>

<template>
  <div class="reading-mode" role="group" aria-label="切换视图">
    <button type="button" :aria-pressed="!modelValue" @click="$emit('update:modelValue', false)">{{ classic }}</button>
    <button type="button" :aria-pressed="modelValue" @click="$emit('update:modelValue', true)">{{ book }}</button>
  </div>
</template>

<style scoped>
.reading-mode {
  display:inline-flex; align-items:center; padding:3px; gap:2px;
  background:color-mix(in srgb,var(--bg) 72%,var(--surface)); border:1px solid var(--line);
  border-radius:12px; white-space:nowrap;
}
.reading-mode button {
  background:transparent; color:var(--muted); border:1px solid transparent; border-radius:9px;
  min-height:32px; min-width:44px; padding:4px 12px; cursor:pointer; font:500 13px/1.5 var(--font-sans);
}
.reading-mode button:hover { color:var(--ink); }
.reading-mode button[aria-pressed=true] {
  color:var(--accent-deep); font-weight:650; background:var(--surface-raised); border-color:var(--line);
  box-shadow:0 1px 3px rgb(30 18 8 / 8%);
}
@media (max-width:720px) { .reading-mode button { padding-inline:7px; } }
@media (pointer:coarse) { .reading-mode button { min-height:44px; } }
</style>
