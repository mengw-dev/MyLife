<script setup lang="ts">
defineProps<{
  text?: string
}>()
</script>

<template>
  <div class="app-empty" role="status">
    <span class="empty-icon" aria-hidden="true">
      <svg viewBox="0 0 48 48" width="38" height="38" fill="none" stroke="currentColor" stroke-width="1.35" stroke-linecap="round" stroke-linejoin="round">
        <path d="M8 12c6-2 11-.5 16 4 5-4.5 10-6 16-4v25c-6-2-11-.5-16 4-5-4.5-10-6-16-4V12Z" />
        <path d="M24 16v25M14 20c3-.3 5 .3 7 2M14 26c3-.3 5 .3 7 2M27 22c2-1.7 4-2.3 7-2" />
        <path d="m36 5 .8 2.2L39 8l-2.2.8L36 11l-.8-2.2L33 8l2.2-.8L36 5Z" class="empty-star" />
      </svg>
    </span>
    <p class="empty-text">{{ text ?? '这里还是一片空白' }}</p>
    <span class="empty-footnote" aria-hidden="true">留白，也是故事的一部分</span>
  </div>
</template>

<style scoped>
.app-empty {
  display: flex;
  flex-direction: column;
  align-items: center;
  padding: 44px 20px;
  text-align: center;
  color: var(--muted);
}
.empty-icon {
  position: relative;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  width: 76px;
  height: 76px;
  margin-bottom: 16px;
  border: 1px solid color-mix(in srgb, var(--accent) 14%, var(--line));
  border-radius: 50%;
  background: var(--accent-soft);
  color: var(--accent);
}
.empty-icon::before,
.empty-icon::after {
  content: '';
  position: absolute;
  inset: -9px;
  border: 1px solid color-mix(in srgb, var(--accent) 10%, transparent);
  border-radius: 50%;
}
.empty-icon::after { inset: -18px; border-style: dashed; opacity: .55; }
.empty-star { fill: color-mix(in srgb, var(--accent) 14%, transparent); }
:root:not(.reduce-motion) .empty-icon { animation: ml-empty-breathe 4.8s ease-in-out infinite; }
.empty-text { color: var(--ink-2); font: 550 17px/1.7 var(--font-serif); text-wrap: balance; }
.empty-footnote { margin-top: 7px; color: var(--muted); font: 400 11px/1.6 var(--font-sans); letter-spacing: .08em; }
</style>
