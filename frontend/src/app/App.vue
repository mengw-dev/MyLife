<script setup lang="ts">
import { ElConfigProvider } from 'element-plus'
import zhCn from 'element-plus/es/locale/lang/zh-cn'
import { provide, ref } from 'vue'
import { bookPassageKey, useBookPassage } from '@/modules/yearbook/useBookPassage'
import { useRoute, useRouter } from 'vue-router'
import { useAuthStore } from '@/stores/auth'
import SessionUnavailable from './SessionUnavailable.vue'

const auth = useAuthStore()
const { props } = useBookPassage()
provide(bookPassageKey, props)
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
    <!-- 等待长卷数据和路由组件期间保留体验面板。私人页面仍按会话隔离。 -->
    <RouterView
      v-else-if="route.meta.public || auth.isLoggedIn || ['login', 'register', 'recover-password'].includes(String(route.name))"
      :key="route.name === 'login' ? 'login' : auth.generation"
    />
  </ElConfigProvider>
</template>
