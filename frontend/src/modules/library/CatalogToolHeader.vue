<script setup lang="ts">
import CatalogReturnLink from './CatalogReturnLink.vue'

defineProps<{ title: string; count?: string }>()
</script>
<template>
  <header class="tool-heading">
    <CatalogReturnLink />
    <div class="heading-text"><div><small>FROM YOUR RECORDS</small><h1>{{ title }}</h1></div><span v-if="count">{{ count }}</span></div>
    <slot />
  </header>
</template>
<style scoped>
.tool-heading { display:flex; align-items:center; flex-wrap:wrap; gap:8px 16px; margin:0 0 14px; }
.heading-text { display:flex; flex:1 1 auto; align-items:baseline; flex-wrap:wrap; gap:2px 9px; }
.heading-text small { display:block; margin-bottom:3px; color:var(--warm); font:600 8px/1.4 var(--font-sans); letter-spacing:.16em; }
h1 { margin:0; color:var(--ink); font:600 clamp(25px,2.4vw,34px)/1.25 var(--font-serif); letter-spacing:-.035em; }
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
