<script setup lang="ts">
defineProps<{ loading: boolean; error?: string; label?: string }>()
defineEmits<{ retry: [] }>()
</script>

<template>
  <div v-if="loading" class="resource-state" role="status">{{ label || '正在翻阅…' }}</div>
  <div v-else-if="error" class="resource-state" role="alert">
    <strong>暂时无法打开</strong>
    <p>{{ error }}</p>
    <button type="button" class="quiet-button" @click="$emit('retry')">重试</button>
  </div>
  <slot v-else />
</template>

<style scoped>
.resource-state { min-height: 130px; padding: 26px; display: grid; place-items: center; align-content: center; gap: 9px; text-align: center; border: 1px dashed var(--line-strong); border-radius: var(--radius-card); color: var(--muted); }
.resource-state strong { color: var(--ink); }
</style>
