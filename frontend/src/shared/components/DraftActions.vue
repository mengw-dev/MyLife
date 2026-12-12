<script setup lang="ts">
import AppPopover from './AppPopover.vue'

defineProps<{ busy: boolean }>()
defineEmits<{ discard: [] }>()
</script>

<template>
  <AppPopover title="草稿操作" :width="160" compact>
    <template #trigger>更多</template>
    <template #default="{ close }">
      <button type="button" :disabled="busy" @click="close(); $emit('discard')">删除草稿</button>
    </template>
  </AppPopover>
</template>

<style scoped>
button { width:100%; min-height:44px; border:0; background:none; color:var(--danger); }
button:hover { background:var(--bg-soft); }
</style>
