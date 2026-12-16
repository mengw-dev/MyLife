<script setup lang="ts">
import { useId } from 'vue'
import { useTheme } from '@/shared/composables/useTheme'
import { reducedMotion, systemReducedMotion } from '@/shared/composables/useMotionPreference'

defineProps<{ showThemeLabel?: boolean; part?: 'theme' | 'motion' }>()
const { preference, setTheme } = useTheme()
const group = useId()
const themes = [
  { value: 'system', label: '跟随系统' },
  { value: 'light', label: '浅色' },
  { value: 'dark', label: '深色' },
] as const
</script>

<template>
  <div v-if="part !== 'motion'" class="theme-row">
    <h3 v-if="showThemeLabel">外观主题</h3>
    <fieldset class="theme-options" aria-label="外观主题">
      <label v-for="theme in themes" :key="theme.value">
        <input type="radio" :name="group" :value="theme.value" :checked="preference === theme.value" @change="setTheme(theme.value)">
        <span><i v-if="showThemeLabel" :class="theme.value" aria-hidden="true" />{{ theme.label }}</span>
      </label>
    </fieldset>
  </div>
  <slot />
  <label v-if="part !== 'theme'" class="motion-field"><span>减少动效 <small v-if="systemReducedMotion">由系统开启</small></span><input v-model="reducedMotion" :disabled="systemReducedMotion" type="checkbox" role="switch"></label>
</template>

<style scoped>
.theme-row { display:flex; align-items:center; justify-content:space-between; flex-wrap:wrap; gap:10px 16px; }
.theme-row h3 { margin:0; font:500 15px/1.5 var(--font-sans); }
.theme-options { min-width:0; display:flex; flex:1; gap:3px; padding:3px; margin:0; border:1px solid var(--line); border-radius:10px; background:var(--bg); }
.theme-row h3 + fieldset { max-width:320px; flex-basis:260px; }
.theme-options i { display:block; width:13px; height:13px; border-radius:50%; border:1px solid var(--line-strong); }
.theme-options i.light { background:#f5f4f0; }
.theme-options i.dark { background:#1a1613; }
.theme-options i.system { background:linear-gradient(100deg,#f5f4f0 50%,#1a1613 50%); }
.theme-options label { position:relative; flex:1; }
.theme-options input { position:absolute; inset:0; opacity:0; margin:0; width:100%; height:100%; cursor:pointer; }
.theme-options span { display:flex; min-height:34px; align-items:center; justify-content:center; gap:6px; white-space:nowrap; border-radius:6px; color:var(--ink-2); font-size:13px; }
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
