<script setup lang="ts">
import AppImage from '@/shared/components/AppImage.vue'
import { mediaThumbnailUrl } from '@/shared/utils/media'

defineProps<{ date: string; coverId?: string }>()
</script>

<template>
  <div class="saved-mark" aria-hidden="true">
    <AppImage v-if="coverId" class="saved-photo" :src="mediaThumbnailUrl(coverId)" ratio="3 / 2" />
    <small>{{ date.slice(0, 4) }} 年 {{ Number(date.slice(5, 7)) }} 月</small>
    <b>{{ date.slice(8) }}</b>
    <svg viewBox="0 0 280 30" fill="none" stroke="currentColor">
      <path d="M0 17 Q35 1 70 15 T140 15 T210 15 T280 14" opacity=".55" />
      <circle cx="140" cy="15" r="8" fill="var(--surface)" />
      <circle class="node" cx="140" cy="15" r="4" fill="currentColor" />
    </svg>
  </div>
</template>

<style scoped>
.saved-mark {
  display: grid;
  justify-items: center;
  gap: 5px;
  width: min(280px, 100%);
  color: var(--warm);
  font-weight: 600;
  letter-spacing: .08em;
}
.saved-photo {
  width: 90px;
  margin-bottom: 8px;
  border-radius: 10px;
  box-shadow: var(--shadow-card);
}
b { font: 500 54px/1 var(--font-numeral); color: var(--ink); }
svg { width: 100%; mask-image: linear-gradient(90deg, transparent, black 26% 74%, transparent); }
.node { transform-origin: 140px 15px; }
@media (prefers-reduced-motion: no-preference) {
  :root:not(.reduce-motion) .saved-photo { animation: settle .52s ease-out; }
  :root:not(.reduce-motion) .node { animation: light-up .7s .14s ease-out both; }
}
@keyframes settle {
  from { opacity: 0; transform: translateY(-14px) rotate(-4deg); }
}
@keyframes light-up {
  from { transform: scale(0); }
  55% { transform: scale(1.45); filter: drop-shadow(0 0 5px currentColor); }
}
</style>
