<script setup lang="ts">
import { ElConfigProvider } from 'element-plus'
import zhCn from 'element-plus/es/locale/lang/zh-cn'
import { ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { useAuthStore } from '@/stores/auth'
import SessionUnavailable from './SessionUnavailable.vue'

const auth = useAuthStore()
const route = useRoute()
const router = useRouter()
const retrying = ref(false)
const retryFailed = ref(false)

async function retrySession() {
  if (retrying.value) return
  retrying.value = true
  try {
    // 重走当前地址的登录守卫，等重定向完成后再挂载目标页。
    await router.replace({ path: route.path, query: route.query, hash: route.hash, force: true })
    retryFailed.value = auth.restoreFailed
  } catch {
    window.location.reload()
  } finally {
    retrying.value = false
  }
}
</script>

<template>
  <ElConfigProvider :locale="zhCn">
    <SessionUnavailable
      v-if="!route.meta.public && (auth.restoreFailed || retrying)"
      :retrying="retrying"
      :retry-failed="retryFailed"
      @retry="retrySession"
    />
    <RouterView
      v-else-if="route.meta.public || auth.isLoggedIn || ['login', 'register', 'recover-password'].includes(String(route.name))"
      :key="auth.generation"
    />
  </ElConfigProvider>
</template>
