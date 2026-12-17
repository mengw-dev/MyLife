<script setup lang="ts">
import { useRouter } from 'vue-router'

const props = withDefaults(defineProps<{
  fallback?: string
  label?: string
  to?: string
}>(), {
  fallback: '/timeline',
  label: '返回上一页',
})

const router = useRouter()

function goBack() {
  if (props.to && window.history.state?.back === props.to) router.back()
  else if (props.to) void router.push(props.to)
  else if (typeof window.history.state?.back === 'string') router.back()
  else void router.push(props.fallback)
}
</script>

<template>
  <button type="button" class="app-back-button" :aria-label="label" @click="goBack">
    <svg viewBox="0 0 20 20" width="18" height="18" aria-hidden="true" fill="none" stroke="currentColor" stroke-width="1.6" stroke-linecap="round" stroke-linejoin="round">
      <path d="m11.5 4.5-5 5.5 5 5.5M7 10h9" />
    </svg>
    <span>{{ label }}</span>
  </button>
</template>

<style scoped>
.app-back-button {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  gap: 6px;
  min-height: 40px;
  padding: 7px 12px 7px 9px;
  border: 1px solid transparent;
  border-radius: 999px;
  background: transparent;
  color: var(--muted);
  font: 550 13px/1.4 var(--font-sans);
  white-space: nowrap;
  transition: color var(--dur) var(--ease), background-color var(--dur) var(--ease), border-color var(--dur) var(--ease);
}
.app-back-button:is(:hover, :focus-visible) {
  border-color: var(--line);
  background: var(--surface);
  color: var(--ink);
}
.app-back-button svg { transition: transform var(--dur) var(--ease); }
:root:not(.reduce-motion) .app-back-button:hover svg { transform: translateX(-2px); }
@media (max-width: 680px) {
  .app-back-button { width: 40px; padding: 0; }
  .app-back-button span { position: absolute; width: 1px; height: 1px; overflow: hidden; clip-path: inset(50%); }
}
</style>
