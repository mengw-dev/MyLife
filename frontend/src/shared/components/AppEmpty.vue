<script setup lang="ts">
defineProps<{
  text?: string
}>()
</script>

<template>
  <div class="app-empty" role="status">
    <p class="empty-text">{{ text ?? '这里还是一片空白' }}</p>
  </div>
</template>

<style scoped>
.app-empty {
  padding: 48px 16px;
  text-align: center;
  color: var(--muted);
}
.empty-text {
  font: 14px/1.7 var(--font-sans);
  text-wrap:balance;
}
</style>
