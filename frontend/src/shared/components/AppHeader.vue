<script setup lang="ts">
import { defineAsyncComponent, computed, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { useAuthStore } from '@/stores/auth'
import { usePreviewStore } from '@/stores/preview'
import { ElMessageBox } from 'element-plus'
import AppPopover from './AppPopover.vue'
import ThemeSelect from './ThemeSelect.vue'
import { PATHS } from '@/shared/constants/paths'

defineProps<{ managing?: boolean }>()

const auth = useAuthStore()
const preview = usePreviewStore()
const route = useRoute()
const router = useRouter()
const demo = computed(() => route.meta.demo === true)
const home = computed(() => demo.value || !auth.isLoggedIn ? '/demo' : '/timeline')
const initial = computed(() => Array.from(auth.displayName)[0]?.toUpperCase())

const ExportDialog = defineAsyncComponent(() => import('@/modules/data-management/ExportDialog.vue'))
const exportOpen = ref(false)
const exportRequested = computed(() => route.name === 'account-settings' && route.query.dialog === 'export')
function closeExport() {
  exportOpen.value = false
  if (exportRequested.value) void router.replace({ path: route.path, query: { ...route.query, dialog: undefined } })
}
function openExport() {
  accountOpen.value = false
  exportOpen.value = true
}

const accountOpen = ref(false)
watch(() => route.fullPath, () => { accountOpen.value = false })

async function logout() {
  try {
    if (auth.user?.trial || preview.hasDraft) {
      const title = auth.user?.trial ? '退出体验' : '退出登录'
      const message = auth.user?.trial ? '退出会清除本次体验数据和草稿。' : '退出会丢弃当前未保存的草稿。'
      await ElMessageBox.confirm(message, title, {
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
        <span>MyLife</span>
      </RouterLink>
      <nav class="header-actions" aria-label="主导航">
        <ThemeSelect v-if="demo && Number(route.meta.depth) > 3" />
        <RouterLink v-if="demo" class="header-link" :to="auth.isLoggedIn ? '/timeline' : '/login'">我的年鉴</RouterLink>
        <template v-else-if="auth.isLoggedIn">
          <RouterLink class="top-link" :aria-current="route.path.startsWith('/timeline') ? 'page' : undefined" to="/timeline">年鉴</RouterLink>
          <RouterLink class="top-link" :aria-current="managing ? 'page' : undefined" to="/manage">记录库</RouterLink>
          <RouterLink class="top-link settings-link" :to="PATHS.settings">设置</RouterLink>
          <AppPopover v-model="accountOpen" title="账号菜单" :width="248" class="account">
            <template #trigger><span :aria-label="auth.displayName + '的账号菜单'">{{ initial }}</span></template>
            <template #heading>
              <div class="menu-identity">
                <span class="avatar-initial" aria-hidden="true">{{ initial }}</span>
                <div><strong>{{ auth.displayName }}</strong>
                  <small v-if="auth.user?.trial">临时体验账号</small>
                  <small v-else-if="auth.user?.username !== auth.displayName">{{ auth.user?.username }}</small>
                </div>
              </div>
            </template>
            <div class="account-menu">
              <RouterLink :to="PATHS.settings" @click="accountOpen = false">外观与账号设置</RouterLink>
              <button type="button" @click="openExport">导出记录</button>
              <RouterLink to="/demo" @click="accountOpen = false">公开年鉴</RouterLink>
              <button type="button" @click="logout">{{ auth.user?.trial ? '退出体验' : '退出登录' }}</button>
            </div>
          </AppPopover>
        </template>
      </nav>
    </div>
  </header>
  <ExportDialog v-if="auth.isLoggedIn && (exportOpen || exportRequested)" @close="closeExport" />
</template>

<style scoped>
.app-header { position: sticky; top: 0; z-index: 20; background: var(--bg); border-bottom: 1px solid var(--line); }
.header-inner { box-sizing: border-box; max-width: var(--journey-width); padding: 0 var(--journey-gutter); min-height: 66px; margin: auto; display: flex; align-items: center; justify-content: space-between; gap: 10px; }
.brand { display: inline-flex; align-items: center; gap: 9px; font: 600 24px/1 var(--font-numeral); color: var(--ink); }
.brand-icon { display: grid; place-items: center; width: 35px; height: 35px; border-radius: 9px; background: var(--accent-soft); color: var(--accent-deep); }
.header-actions { display: flex; align-items: center; gap: clamp(8px, 2vw, 20px); font-size: 13px; }
.header-link { border: 0; border-radius: 999px; min-height: 38px; display: inline-flex; align-items: center; padding: 4px 13px; color: var(--accent-deep); white-space: nowrap; }
.header-link:hover { background: var(--accent-soft); }
.account { position: relative; }
.account :deep(.popover-trigger) { width:38px; padding:0; border:0; border-radius:50%; background:var(--accent-soft); color:var(--accent-deep); }
.account-menu { display:grid; gap:2px; }
.menu-identity { display:flex; align-items:center; gap:10px; min-width:0; }
.menu-identity div { min-width:0; overflow-wrap:anywhere; }
.menu-identity strong { display:block; font:600 16px/1.5 var(--font-sans); }
.menu-identity small { color:var(--muted); font:var(--type-meta); }
.avatar-initial { display:grid; flex:none; place-items:center; width:36px; height:36px; border-radius:50%; color:var(--accent-deep); background:var(--accent-soft); font-weight:600; }
.account-menu a,.account-menu button { display:flex; align-items:center; min-height:40px; padding:7px 10px; border:0; border-radius:7px; background:none; text-align:left; color:var(--ink-2); font:500 14px/1.5 var(--font-sans); }
.account-menu :is(a,button):is(:hover,:focus-visible) { background:var(--bg-soft); color:var(--ink); }
.account-menu::before,.account-menu button:last-child::before { content:''; height:1px; background:var(--line); }
.account-menu button:last-child { position:relative; margin-top:10px; }
.account-menu button:last-child::before { position:absolute; inset:-6px 0 auto; }
@media (max-width: 400px) { .brand { font-size: 20px; gap: 5px; } .brand-icon { width: 28px; height: 28px; } .header-link { padding-inline: 8px; } .header-actions { font-size: 12px; } }
@media (max-width: 420px) {
  .header-inner:has(.account) { flex-wrap: wrap; padding-block: 8px; gap: 6px; }
  .header-actions:has(.account) { flex: 1 1 auto; justify-content: flex-end; flex-wrap: wrap; }
}
.brand {font:italic 600 28px Georgia,serif;letter-spacing:-1px}.header-actions:has(.account){flex:1}.account{margin-left:auto}.header-inner:has(.account){gap:clamp(16px,4vw,48px)}.top-link {padding:10px 2px;color:var(--muted)}.top-link[aria-current]{color:var(--ink);text-decoration:underline;text-underline-offset:7px}
.settings-link { margin-inline-start:auto; }
.settings-link + .account { margin-left:0; }
@media (max-width:600px) {
  .settings-link { display:none; }
  .settings-link + .account { margin-left:auto; }
}
</style>
