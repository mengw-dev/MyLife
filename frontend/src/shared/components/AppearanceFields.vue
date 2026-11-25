<script setup lang="ts">
import { useId } from 'vue'
import { useTheme } from '@/shared/composables/useTheme'
import { reducedMotion } from '@/shared/composables/useMotionPreference'

defineProps<{ preview?: boolean }>()
const { preference, setTheme } = useTheme()
const group = useId()
const themes = [
  { value: 'system', label: '跟随系统' },
  { value: 'light', label: '浅色' },
  { value: 'dark', label: '深色' },
] as const
</script>

<template>
  <fieldset v-if="preview" class="swatches" aria-label="外观主题">
    <label v-for="theme in themes" :key="theme.value" class="swatch">
      <span :class="['sample', theme.value]" aria-hidden="true"><i/><b/></span>
      <span class="caption"><input type="radio" :name="group" :value="theme.value"
        :checked="preference === theme.value" @change="setTheme(theme.value)">{{ theme.label }}</span>
    </label>
  </fieldset>
  <fieldset v-else class="theme-options">
    <legend>外观主题</legend>
    <label v-for="theme in themes" :key="theme.value">
      <input type="radio" :name="group" :value="theme.value" :checked="preference === theme.value" @change="setTheme(theme.value)">
      <span>{{ theme.label }}</span>
    </label>
  </fieldset>
  <label class="motion-field"><span>减少动效</span><input v-model="reducedMotion" type="checkbox" role="switch"></label>
</template>

<style scoped>
.swatches { display:grid; grid-template-columns:repeat(3,minmax(0,1fr)); gap:8px; border:0; padding:0; margin:0; }
.swatch { display:grid; gap:10px; min-width:0; padding:6px 6px 9px; border:1px solid var(--line); border-radius:10px; cursor:pointer; }
.swatch:has(:checked) { border-color:var(--accent); background:var(--accent-soft); }
.swatch:focus-within { outline:2px solid var(--accent); outline-offset:2px; }
.sample { position:relative; height:clamp(46px,6vw,72px); overflow:hidden; background:#f4f3fa; border-radius:6px; color:#7569ad; }
.sample.dark { background:#162338; color:#78cdb4; }
.sample.system { background:linear-gradient(110deg,#f4f3fa 50%,#162338 50%); }
.sample i { position:absolute; width:150%; height:55%; top:17%; left:-25%; border-bottom:1px solid currentColor; border-radius:50%; transform:rotate(-7deg); }
.sample b { position:absolute; width:7px; height:7px; top:60%; left:59%; border-radius:50%; background:currentColor; }
.caption { display:flex; gap:5px; align-items:center; justify-content:center; font-size:13px; }
.caption input { margin:0; accent-color:var(--accent-deep); }
.theme-options { min-width:0; display:flex; gap:3px; padding:3px; margin:0; border:0; border-radius:8px; background:var(--bg); }
.theme-options legend { float:left; position:absolute; width:1px; height:1px; overflow:hidden; clip-path:inset(50%); }
.theme-options label { position:relative; flex:1; }
.theme-options input { position:absolute; inset:0; opacity:0; margin:0; width:100%; height:100%; cursor:pointer; }
.theme-options span { display:grid; min-height:36px; place-items:center; border-radius:6px; color:var(--ink-2); font-size:13px; }
.theme-options :checked + span { color:var(--accent-deep); background:var(--accent-soft); font-weight:600; }
.theme-options :focus-visible + span { outline:2px solid var(--accent); }
@media(forced-colors:active) { .theme-options :checked + span { border:2px solid Highlight; } }
.motion-field { display:flex; justify-content:space-between; align-items:center; gap:12px; margin-top:18px; padding-top:16px; border-top:1px solid var(--line); cursor:pointer; }
.motion-field input { appearance:none; width:38px; height:22px; margin:0; padding:2px; border:1px solid var(--line-strong); border-radius:12px; background:var(--bg-soft); cursor:pointer; }
.motion-field input::before { content:''; display:block; width:16px; height:16px; border-radius:50%; background:var(--muted); }
.motion-field input:checked { background:var(--accent-deep); }
.motion-field input:checked::before { transform:translateX(16px); background:var(--surface); }
@media(forced-colors:active) { .motion-field input { appearance:auto; } }
</style>
