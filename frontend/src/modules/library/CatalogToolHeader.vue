<script setup lang="ts">
import CatalogReturnLink from './CatalogReturnLink.vue'

defineProps<{ title: string; count?: string }>()
</script>
<template>
  <header class="tool-heading">
    <CatalogReturnLink />
    <div class="heading-text"><h1>{{ title }}</h1><span v-if="count">{{ count }}</span></div>
    <slot />
  </header>
</template>
<style scoped>
.tool-heading { display:flex; align-items:center; flex-wrap:wrap; gap:8px 16px; margin:0 0 14px; }
.heading-text { display:flex; flex:1 1 auto; align-items:baseline; flex-wrap:wrap; gap:2px 9px; }
h1 { margin:0; color:var(--ink); font:600 clamp(19px,1.7vw,24px)/1.35 var(--font-sans); }
.heading-text span { color:var(--muted); font:var(--type-meta); }
.tool-heading :deep(.el-button) { margin:0; min-height:36px; }
@media (max-width:560px) {
  .tool-heading { gap:8px; margin-bottom:10px; }
  .heading-text { flex:1 1 min-content; }
  h1 { white-space:nowrap; }
  .heading-text span { white-space:nowrap; }
}
@media (max-width:360px) {
  .tool-heading { gap:5px; }
  .tool-heading :deep(.el-button) { padding-inline:8px; }
  .heading-text { min-width:0; }
  h1 { font-size:17px; }
}
</style>
