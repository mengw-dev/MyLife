<script setup lang="ts">
import { ElConfigProvider } from 'element-plus'
import zhCn from 'element-plus/es/locale/lang/zh-cn'
import { useAuthStore } from '@/stores/auth'

const auth = useAuthStore()
</script>

<template>
  <ElConfigProvider :locale="zhCn">
    <RouterView :key="auth.generation" />
  </ElConfigProvider>
</template>
