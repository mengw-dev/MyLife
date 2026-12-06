<script setup lang="ts">
import { ElConfigProvider } from 'element-plus'
import zhCn from 'element-plus/es/locale/lang/zh-cn'
import { useAuthStore } from '@/stores/auth'
import ResourceState from '@/shared/components/ResourceState.vue'

const auth = useAuthStore()

function retrySession() {
  window.location.reload()
}
</script>

<template>
  <ElConfigProvider :locale="zhCn">
    <main v-if="auth.restoreFailed" class="app-page">
      <ResourceState :loading="false" error="暂时无法确认登录状态，请稍后重试。" @retry="retrySession" />
    </main>
    <RouterView v-else :key="auth.generation" />
  </ElConfigProvider>
</template>
