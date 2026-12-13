<script setup lang="ts">
defineProps<{
  title: string
  description?: string
  action?: string
  filtered?: boolean
  compact?: boolean
  illustration?: 'book' | 'flag' | 'photo' | 'cloud' | 'clock' | 'house'
}>()
defineEmits<{ action: [] }>()
</script>

<template>
  <section class="collection-empty" :class="{ compact }">
    <svg viewBox="0 0 200 122" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true">
      <ellipse cx="100" cy="104" rx="75" ry="6" fill="currentColor" opacity=".09" stroke="none" />
      <g v-if="filtered">
        <circle cx="92" cy="56" r="33" fill="var(--surface)" />
        <path d="M116 80l23 23" stroke-width="6" />
        <path d="M74 46h34M74 56h25M74 66h15" opacity=".6" />
      </g>
      <g v-else-if="illustration === 'photo'">
        <rect x="43" y="21" width="114" height="81" rx="10" fill="var(--surface)" />
        <circle cx="76" cy="44" r="9" fill="var(--warm)" stroke="none" />
        <path d="M54 84l27-21 14 11 24-26 27 32v10H54Z" fill="var(--accent-soft)" />
      </g>
      <g v-else-if="illustration === 'flag'">
        <path d="M28 91q40-30 74 0 30 22 70-5" />
        <path d="M91 85V24q20-12 48 2v35q-24-14-48-2" fill="var(--accent-soft)" />
        <circle cx="91" cy="84" r="5" fill="var(--warm)" stroke="var(--surface)" />
      </g>
      <g v-else-if="illustration === 'cloud'">
        <path d="M66 91a21 21 0 0 1-2-42 35 35 0 0 1 67-1 22 22 0 1 1 3 43Z" fill="var(--accent-soft)" />
        <path d="M78 51h44v50H78z" fill="var(--surface)" />
        <path d="M87 65h26m-26 10h26m-26 10h14" stroke="var(--warm)" />
      </g>
      <g v-else-if="illustration === 'clock'">
        <circle cx="100" cy="64" r="39" fill="var(--surface)" />
        <path d="M100 39v25l18 10" stroke="var(--warm)" stroke-width="4" />
        <path d="M49 64H31m22 14H42m12-28h-9" />
      </g>
      <g v-else-if="illustration === 'house'">
        <circle cx="134" cy="45" r="16" fill="var(--warm)" stroke="none" />
        <path d="M26 98q84-17 148 0M54 69l39-32 39 32" />
        <path d="M65 60v33h56V60L93 37Z" fill="var(--surface)" />
        <path d="M85 92V68h16v24" fill="var(--accent-soft)" />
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
    <p v-if="description">{{ description }}</p>
    <button v-if="action" type="button" :class="filtered ? 'quiet-button' : 'primary-link'" @click="$emit('action')">{{ action }}</button>
  </section>
</template>

<style scoped>
.collection-empty {
  flex: 1;
  min-height: min(66dvh, 680px);
  display: grid;
  justify-items: center;
  align-content: center;
  text-align: center;
  padding: clamp(32px, 7vh, 76px) 16px clamp(48px, 11vh, 104px);
  background: radial-gradient(ellipse closest-side, var(--bg) 10%, transparent 100%);
}
svg { width: clamp(140px, 20vw, 196px); color: var(--accent); margin-bottom: 20px; }
h2 { font: 600 clamp(23px, 3vw, 31px)/1.45 var(--font-serif); max-width: 24em; overflow-wrap: anywhere; text-wrap: balance; }
p { color: var(--ink-2); margin: 10px 0 24px; font-size: 15px; text-wrap: balance; }
button { min-height: 44px; padding-inline: 22px; font-size: 14px; }
.compact { min-height: 0; padding: 26px 12px; background: none; }
.compact svg { width: 100px; margin-bottom: 14px; }
.compact h2 { font-size: 18px; }
.compact p { margin-bottom: 0; }
</style>
