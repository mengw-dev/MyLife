<script setup lang="ts">
import type { Component } from 'vue'
import { ElDialog } from 'element-plus'
import '@/styles/dialog.css'

defineProps<{
  visible: boolean
  title: string
  icon?: Component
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
    <template v-if="icon" #header="{ titleId }">
      <h2 :id="titleId" class="el-dialog__title">
        <span class="dialog-symbol" aria-hidden="true"><component :is="icon" /></span>
        {{ title }}
      </h2>
      <slot name="header-actions" />
    </template>
    <slot />
    <template v-if="$slots.footer" #footer>
      <slot name="footer" />
    </template>
  </ElDialog>
</template>
