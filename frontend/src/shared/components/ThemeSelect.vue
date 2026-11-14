<script setup lang="ts">
import { useTheme, type ThemePreference } from '@/shared/composables/useTheme'
import { reducedMotion } from '@/shared/composables/useMotionPreference'
import AppPopover from './AppPopover.vue'
const { preference, setTheme } = useTheme()
</script>

<template>
  <AppPopover title="外观" :width="270">
    <template #trigger>{{ preference === 'system' ? '跟随系统' : preference === 'dark' ? '深色' : '浅色' }} <span aria-hidden="true">⌄</span></template>
    <label class="theme-field">外观主题<select aria-label="外观主题" :value="preference" @change="setTheme(($event.target as HTMLSelectElement).value as ThemePreference)">
    <option value="system">跟随系统</option>
    <option value="light">浅色</option>
    <option value="dark">深色</option>
  </select></label>
  <label class="motion-field"><input v-model="reducedMotion" type="checkbox">减少动效</label>
  </AppPopover>
</template>

<style scoped>
select { font: inherit; color: var(--ink-2); background: var(--bg); border: 1px solid var(--line-strong); padding: 5px 6px; border-radius: 7px; min-height: 36px; }
.theme-field { display:grid; gap:8px; font-size:12px; color:var(--muted); }.motion-field { display:flex; align-items:center; gap:8px; padding-top:20px; font-size:13px; }
</style>
