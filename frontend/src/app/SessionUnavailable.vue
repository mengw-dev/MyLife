<script setup lang="ts">
defineProps<{ retrying: boolean; retryFailed: boolean }>()
defineEmits<{ retry: [] }>()
</script>

<template>
  <main class="session-unavailable" aria-labelledby="session-title">
    <svg class="lake" aria-hidden="true" viewBox="0 0 360 144" fill="none">
      <defs>
        <linearGradient id="shore">
          <stop stop-color="currentColor" stop-opacity="0" />
          <stop offset=".26" stop-color="currentColor" />
          <stop offset=".74" stop-color="currentColor" />
          <stop offset="1" stop-color="currentColor" stop-opacity="0" />
        </linearGradient>
      </defs>
      <g class="sun" fill="currentColor">
        <circle cx="206" cy="54" r="39" opacity=".06" />
        <circle cx="206" cy="54" r="25" opacity=".12" />
        <circle cx="206" cy="54" r="15" />
      </g>
      <path fill="url(#shore)" opacity=".14" d="M0 86Q24 86 78 64T159 62Q191 82 221 71T272 59Q290 59 360 89V96H0Z" />
      <path fill="url(#shore)" opacity=".2" d="M0 69Q46 56 105 81T235 78T360 81V96H0Z" />
      <g stroke-linecap="round" stroke-width="1.4">
        <path stroke="url(#shore)" d="M0 96H360M33 105H91M72 116H134M263 106H319M241 120H278" />
        <path class="sun" stroke="currentColor" d="M183 101h44m-32 6h24m-35 7h25m-10 8h17m-15 8h6" />
        <path stroke="currentColor" d="M110 32q6 0 9 5 3-6 9-7m6 11q4 0 6 3 2-4 6-5" />
      </g>
      <path fill="currentColor" d="M109 96h41l-6 6h-28zM130 62v30h-16q12-13 16-30m3 8 12 22h-12z" />
    </svg>
    <div class="signature">MyLife</div>
    <h1 id="session-title">暂时无法打开年鉴</h1>
    <p role="status">
      <template v-if="retrying">正在确认登录状态…</template>
      <template v-else-if="retryFailed">仍未能连接，请稍后再试。</template>
      <template v-else>未能确认登录状态，请检查网络或稍后重试。</template>
    </p>
    <button class="primary-link" type="button" :disabled="retrying" @click="$emit('retry')">
      <svg viewBox="0 0 24 24" width="18" height="18" aria-hidden="true" fill="none"
        stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round">
        <path d="M20 11a8 8 0 1 0-2 6M20 4v7h-7" />
      </svg>
      {{ retrying ? '连接中…' : '重新连接' }}
    </button>
  </main>
</template>

<style scoped>
.session-unavailable {
  min-height: 100dvh;
  display: grid;
  place-content: center;
  justify-items: center;
  text-align: center;
  padding: 28px 20px max(36px, 10vh);
}
.lake { width: min(82vw, 360px); color: var(--accent); }
.sun { color: var(--warm); }
.signature { margin: 18px 0 10px; font: italic 700 21px/1.2 Georgia, var(--font-serif); color: var(--accent); }
h1 { font: 600 clamp(26px, 4vw, 36px)/1.4 var(--font-serif); }
p { margin: 12px 0 26px; font-size: 15px; color: var(--ink-2); text-wrap: balance; }
.primary-link { min-width: 136px; min-height: 46px; font-size: 15px; }
.primary-link:disabled svg { animation: reconnect 1.2s linear infinite; }
@keyframes reconnect { to { transform: rotate(360deg); } }
@media (max-height: 500px) {
  .session-unavailable { padding-block: 16px; }
  .lake { width: 180px; }
  .signature { margin: 6px 0; }
  p { margin: 6px 0 16px; }
}
</style>
