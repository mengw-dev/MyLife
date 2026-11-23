<script setup lang="ts">
import { useTheme } from '@/shared/composables/useTheme'
import AppearanceFields from './AppearanceFields.vue'
import AppPopover from './AppPopover.vue'
const { preference } = useTheme()
</script>

<template>
  <AppPopover title="外观" :width="270">
    <template #trigger>{{ preference === 'system' ? '跟随系统' : preference === 'dark' ? '深色' : '浅色' }} <span aria-hidden="true">⌄</span></template>
    <AppearanceFields />
  </AppPopover>
</template>
