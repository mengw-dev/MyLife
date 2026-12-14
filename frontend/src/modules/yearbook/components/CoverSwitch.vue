<script setup lang="ts">
import { useCoverPreference } from '../coverPreference'

const { enabled, storageFailed, setEnabled } = useCoverPreference()
</script>

<template>
  <div class="preference">
    <button type="button" role="switch" :aria-checked="enabled" @click="setEnabled(!enabled)">
      <span>进入年鉴时显示封面</span>
      <i aria-hidden="true" />
    </button>
    <small v-if="storageFailed" role="status">浏览器限制了存储，本次有效</small>
  </div>
</template>

<style scoped>
button {
  display:flex; align-items:center; justify-content:space-between; gap:12px; width:100%;
  min-height:44px; padding:0; border:0; border-radius:8px; background:none;
  color:var(--ink-2); font:550 14px/1.4 var(--font-sans);
}
button:hover { color:var(--accent-deep) }
i { width:34px; padding:3px; box-sizing:border-box; background:var(--muted); border-radius:14px }
i::before { content:''; display:block; width:14px; height:14px; background:var(--surface); border-radius:50% }
[aria-checked=true] i { background:var(--accent) }
[aria-checked=true] i::before { transform:translateX(14px) }
small { color:var(--muted); font-size:12px }
@media (forced-colors:active) { i { outline:1px solid ButtonText } i::before { background:ButtonText } }
</style>
