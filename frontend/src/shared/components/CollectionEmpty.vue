<script setup lang="ts">
defineProps<{ title: string; description: string; action: string; filtered?: boolean }>()
defineEmits<{ action: [] }>()
</script>

<template>
  <section class="collection-empty">
    <svg viewBox="0 0 200 122" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true">
      <ellipse cx="100" cy="104" rx="75" ry="6" fill="currentColor" opacity=".09" stroke="none" />
      <g v-if="filtered">
        <circle cx="92" cy="56" r="33" fill="var(--surface)" />
        <path d="M116 80l23 23" stroke-width="6" />
        <path d="M74 46h34M74 56h25M74 66h15" opacity=".6" />
      </g>
      <g v-else>
        <path d="M38 42q34-5 62 9 28-14 62-9v54q-34-5-62 7-28-12-62-7Z" fill="var(--accent-soft)" />
        <path d="M46 32q31-2 54 12 23-14 54-12v55q-31-2-54 12-23-14-54-12Zm54 12v55" fill="var(--surface)" />
        <path d="M57 48q16 0 31 7M57 59q16 0 31 7M57 70q11 0 20 4" opacity=".45" />
        <path d="M128 34v28l6-6 6 4V33" stroke="var(--warm)" fill="var(--warm)" />
      </g>
      <path d="M111 4q0 10 10 10-10 0-10 10 0-10-10-10 10 0 10-10ZM28 61h-8m4-4v8m156 6h-10m5-5v10" stroke="var(--warm)" stroke-width="1.5" />
    </svg>
    <h2 aria-live="polite">{{ title }}</h2>
    <p>{{ description }}</p>
    <button type="button" :class="filtered ? 'quiet-button' : 'primary-link'" @click="$emit('action')">{{ action }}</button>
  </section>
</template>

<style scoped>
.collection-empty {
  flex: 1;
  display: grid;
  justify-items: center;
  align-content: center;
  text-align: center;
  padding: clamp(32px, 7vh, 76px) 16px clamp(48px, 13vh, 128px);
  background: radial-gradient(ellipse closest-side, var(--bg) 10%, transparent 100%);
}
svg { width: clamp(140px, 20vw, 196px); color: var(--accent); margin-bottom: 20px; }
h2 { font: 600 clamp(23px, 3vw, 31px)/1.45 var(--font-serif); max-width: 24em; overflow-wrap: anywhere; text-wrap: balance; }
p { color: var(--ink-2); margin: 10px 0 24px; font-size: 15px; text-wrap: balance; }
button { min-height: 44px; padding-inline: 22px; font-size: 14px; }
</style>
