<script setup lang="ts">
import { computed } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { useAuthStore } from '@/stores/auth'
import { usePreviewStore } from '@/stores/preview'
import { ElMessageBox } from 'element-plus'
import ThemeSelect from './ThemeSelect.vue'

defineProps<{ managing?: boolean }>()

const auth = useAuthStore()
const preview = usePreviewStore()
const route = useRoute()
const router = useRouter()
const demo = computed(() => route.meta.demo === true)
const home = computed(() => demo.value || !auth.isLoggedIn ? '/demo' : '/timeline')

async function logout() {
  try {
    if (preview.hasDraft) {
      await ElMessageBox.confirm('退出会丢弃当前未保存的草稿。', '退出登录', {
        confirmButtonText: '退出', cancelButtonText: '继续编辑', type: 'warning',
      })
    }
    await auth.logout()
    await router.replace('/demo')
  } catch { /* The request layer displays the error. */ }
}
</script>

<template>
  <header class="app-header">
    <div class="header-inner">
      <RouterLink class="brand" :to="home">
        <span class="brand-icon" aria-hidden="true">
          <svg width="20" height="20" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.4">
            <path d="M12 6c-3-2-6-2-9-1v13c3-1 6-1 9 1 3-2 6-2 9-1V5c-3-1-6-1-9 1Zm0 0v13"/>
          </svg>
        </span>
        <span>MyLife</span>
      </RouterLink>
      <nav class="header-actions" aria-label="主导航">
        <ThemeSelect />
        <RouterLink v-if="demo" class="header-link" :to="auth.isLoggedIn ? '/timeline' : '/login'">我的年鉴 ↗</RouterLink>
        <template v-else-if="auth.isLoggedIn">
          <RouterLink v-if="managing" class="header-link" to="/timeline">← 返回年鉴</RouterLink>
          <RouterLink v-else class="header-link" to="/manage">整理我的记录</RouterLink>
          <details class="account">
            <summary :aria-label="auth.displayName + '的账号菜单'">{{ auth.displayName.slice(0, 1).toUpperCase() }}</summary>
            <div class="account-menu">
              <span>{{ auth.displayName }}</span>
              <RouterLink to="/demo">查看示例</RouterLink>
              <button type="button" @click="logout">退出登录</button>
            </div>
          </details>
        </template>
      </nav>
    </div>
  </header>
</template>

<style scoped>
.app-header { position: sticky; top: 0; z-index: 20; background: var(--bg); border-bottom: 1px solid var(--line); }
.header-inner { max-width: 1240px; padding: 0 clamp(14px, 4vw, 38px); min-height: 66px; margin: auto; display: flex; align-items: center; justify-content: space-between; gap: 10px; }
.brand { display: inline-flex; align-items: center; gap: 9px; font: 600 24px/1 var(--font-numeral); color: var(--ink); }
.brand-icon { display: grid; place-items: center; width: 35px; height: 35px; border-radius: 9px; background: var(--accent-soft); color: var(--accent-deep); }
.header-actions { display: flex; align-items: center; gap: clamp(8px, 2vw, 20px); font-size: 13px; }
.header-link { border: 1px solid var(--line-strong); border-radius: 999px; min-height: 38px; display: inline-flex; align-items: center; padding: 4px 13px; color: var(--accent-deep); white-space: nowrap; }
.header-link:hover { background: var(--accent-soft); }
.account { position: relative; }
summary { list-style: none; cursor: pointer; display: grid; place-items: center; width: 36px; height: 36px; border-radius: 50%; background: var(--accent-soft); color: var(--accent-deep); }
summary::-webkit-details-marker { display: none; }
.account-menu { position: absolute; right: 0; top: calc(100% + 8px); background: var(--surface); border: 1px solid var(--line); border-radius: 10px; box-shadow: var(--shadow-panel); min-width: 150px; display: grid; padding: 10px; gap: 5px; }
.account-menu > * { padding: 7px; text-align: left; overflow-wrap: anywhere; }
.account-menu button { background: none; border: 0; color: var(--ink-2); }
@media (max-width: 400px) { .brand { font-size: 20px; gap: 5px; } .brand-icon { width: 28px; height: 28px; } .header-link { padding-inline: 8px; } .header-actions { font-size: 12px; } }
@media (max-width: 420px) {
  .header-inner:has(.account) { flex-wrap: wrap; padding-block: 8px; gap: 6px; }
  .header-actions:has(.account) { flex: 1 1 auto; justify-content: flex-end; flex-wrap: wrap; }
}
</style>
