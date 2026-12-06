<script setup lang="ts">
import { ElDialog } from 'element-plus'
import '@/styles/dialog.css'

defineProps<{
  visible: boolean
  title: string
  width?: string
  busy?: boolean
  beforeClose?: (done: () => void) => void
}>()

const emit = defineEmits<{
  (e: 'close'): void
}>()
</script>

<template>
  <ElDialog
    class="app-scroll-dialog"
    append-to-body
    :model-value="visible"
    :title="title"
    :width="'min(' + (width || '560px') + ', calc(100vw - 24px))'"
    :before-close="beforeClose"
    :show-close="!busy"
    :close-on-click-modal="!busy"
    :close-on-press-escape="!busy"
    align-center
    destroy-on-close
    @update:model-value="(v: boolean) => !v && emit('close')"
  >
    <slot />
    <template v-if="$slots.footer" #footer>
      <slot name="footer" />
    </template>
  </ElDialog>
</template>
