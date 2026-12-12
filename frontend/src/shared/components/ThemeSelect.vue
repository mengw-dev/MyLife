<script setup lang="ts">
import { useTheme } from '@/shared/composables/useTheme'
import AppearanceFields from './AppearanceFields.vue'
import AppPopover from './AppPopover.vue'
const { preference } = useTheme()

// 点击切换后让出插画。键盘方向键切换时保留焦点，方便继续选择。
function onSelection(event: Event, close: () => void) {
  const input = event.target
  if (input instanceof HTMLInputElement && input.type === 'radio' && !input.matches(':focus-visible')) close()
}
</script>

<template>
  <AppPopover title="外观" :width="270">
    <template #trigger>{{ preference === 'system' ? '跟随系统' : preference === 'dark' ? '深色' : '浅色' }} <span aria-hidden="true">⌄</span></template>
    <template #default="{ close }">
      <div @change="onSelection($event, close)">
        <AppearanceFields />
      </div>
    </template>
  </AppPopover>
</template>
