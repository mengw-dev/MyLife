<script setup lang="ts">
import { defineAsyncComponent, computed, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { useAuthStore } from '@/stores/auth'
import { useSearchReturn } from '@/modules/search/composables/useSearchReturn'
import { useSessionExit } from '@/modules/auth/composables/useSessionExit'
import AppPopover from './AppPopover.vue'
import AccountAvatar from './AccountAvatar.vue'
import AppBackButton from './AppBackButton.vue'
import { PATHS } from '@/shared/constants/paths'

defineProps<{ managing?: boolean }>()

const auth = useAuthStore()
const { exitSession, exiting } = useSessionExit()
const route = useRoute()
const router = useRouter()
const home = computed(() => auth.isLoggedIn ? PATHS.timeline : PATHS.login)
const localBackRoutes = new Set([
  'timeline', 'library',
  'timeline-day', 'timeline-entry', 'manage-note-read',
  'library-new', 'library-edit', 'manage-diary-new', 'manage-diary-edit',
])
const catalogToolRoutes = new Set(['search', 'manage-diaries', 'manage-events', 'manage-study', 'manage-trash'])
const catalogReturnPath = computed(() => {
  const from = route.query.fromCatalog ?? (route.name === 'search' && typeof window !== 'undefined'
    ? window.history.state?.libraryOrigin : undefined)
  if (typeof from !== 'string' || !from.startsWith('/manage/library')) return ''
  const target = router.resolve(from)
  return ['library', 'library-new', 'library-edit'].includes(String(target.name)) ? target.fullPath : ''
})
const isCatalogTool = computed(() => catalogToolRoutes.has(String(route.name)))
const showBack = computed(() => auth.isLoggedIn && !localBackRoutes.has(String(route.name)))
const searchReturn = useSearchReturn()
const albumSearchReturn = computed(() => route.name === 'manage-albums' && searchReturn.value
  ? router.resolve(searchReturn.value).fullPath : undefined)
const backLabel = computed(() => {
  if (albumSearchReturn.value) return '返回搜索结果'
  if (isCatalogTool.value && catalogReturnPath.value) return route.name === 'search' ? '返回记录库' : '返回目录'
  return '返回上一页'
})
const backFallback = computed(() => isCatalogTool.value ? '/manage/library' : '/timeline')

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
</script>

<template>
  <header class="app-header">
    <a class="skip-link" href="#main-content">跳到主要内容</a>
    <div class="header-inner">
      <div class="header-leading">
        <RouterLink class="brand" :to="home" aria-label="MyLife 私人年鉴">
          <svg class="brand-mark" viewBox="6 6 24 24" aria-hidden="true">
            <path d="M9 10.5c3.5-.7 6.5.2 9 2.4 2.5-2.2 5.5-3.1 9-2.4v15c-3.5-.7-6.5.2-9 2.4-2.5-2.2-5.5-3.1-9-2.4v-15Z" fill="none" stroke="currentColor" stroke-width="1.45" stroke-linejoin="round" />
            <path d="M18 13v15" stroke="currentColor" stroke-width="1.45" />
          </svg>
          <span class="brand-copy"><strong>MyLife</strong><small>私人年鉴</small></span>
        </RouterLink>
        <AppBackButton
          v-if="showBack"
          class="header-back"
          :label="backLabel"
          :to="isCatalogTool ? catalogReturnPath || undefined : albumSearchReturn"
          :fallback="backFallback"
        />
        <span v-else class="header-back-slot" aria-hidden="true"></span>
      </div>
      <nav class="header-actions" aria-label="主导航">
        <template v-if="auth.isLoggedIn">
          <RouterLink class="top-link" aria-label="年鉴" :aria-current="route.path.startsWith('/timeline') ? 'page' : undefined" to="/timeline">
            <svg viewBox="0 0 20 20" width="16" height="16" aria-hidden="true" fill="none" stroke="currentColor" stroke-width="1.5" stroke-linecap="round" stroke-linejoin="round"><path d="M3 5.5c2.6-.6 4.9.2 7 2 2.1-1.8 4.4-2.6 7-2v9.5c-2.6-.6-4.9.2-7 2-2.1-1.8-4.4-2.6-7-2V5.5Z" /><path d="M10 7.5v9.5" /></svg>
            年鉴
          </RouterLink>
          <RouterLink class="top-link" aria-label="记录库" :aria-current="managing ? 'page' : undefined" to="/manage">
            <svg viewBox="0 0 20 20" width="16" height="16" aria-hidden="true" fill="none" stroke="currentColor" stroke-width="1.6" stroke-linejoin="round"><path d="M3 4.5h14v11H3z" /><path d="M3 9.5h14M8 4.5v5M12 9.5v6" /></svg>
            记录库
          </RouterLink>
          <RouterLink class="top-link search-link" aria-label="搜索" :aria-current="route.name === 'search' ? 'page' : undefined" to="/search">
            <svg viewBox="0 0 20 20" width="16" height="16" aria-hidden="true" fill="none" stroke="currentColor" stroke-width="1.6" stroke-linecap="round"><circle cx="8.5" cy="8.5" r="5.25" /><path d="m12.5 12.5 4 4" /></svg>
            搜索
          </RouterLink>
          <RouterLink class="top-link settings-link" aria-label="装帧与设置" title="装帧与设置" :aria-current="route.name === 'account-settings' ? 'page' : undefined" :to="PATHS.settings">
            <svg viewBox="0 0 24 24" aria-hidden="true" fill="none" stroke="currentColor" stroke-width="1.65" stroke-linejoin="round">
              <path d="M10 2h4l.6 2.6 2.2 1.3 2.6-.8 2 3.6-2 1.9v2.8l2 1.9-2 3.6-2.6-.8-2.2 1.3L14 22h-4l-.6-2.6-2.2-1.3-2.6.8-2-3.6 2-1.9v-2.8l-2-1.9 2-3.6 2.6.8 2.2-1.3Z" />
              <circle cx="12" cy="12" r="3.3" />
            </svg>
            装帧与设置
          </RouterLink>
          <AppPopover v-model="accountOpen" title="账号菜单" :width="248" class="account">
            <template #trigger>
              <span class="account-trigger-label">{{ auth.displayName }}的账号菜单</span>
              <AccountAvatar />
            </template>
            <template #heading>
              <div class="menu-identity">
                <AccountAvatar />
                <div><strong>{{ auth.displayName }}</strong>
                  <small v-if="auth.user?.trial">临时体验账号</small>
                  <small v-else-if="auth.user?.username !== auth.displayName">{{ auth.user?.username }}</small>
                </div>
              </div>
            </template>
            <div class="account-menu">
              <RouterLink :to="PATHS.settings" @click="accountOpen = false">
                <svg viewBox="0 0 24 24" aria-hidden="true"><path d="M3 7h8m4 0h6M3 17h4m4 0h10"/><circle cx="13" cy="7" r="2"/><circle cx="9" cy="17" r="2"/></svg>年鉴装帧与个人设置
              </RouterLink>
              <button type="button" @click="openExport">
                <svg viewBox="0 0 24 24" aria-hidden="true"><path d="M12 3v12m-5-5 5 5 5-5M4 16v4h16v-4"/></svg>导出记录
              </button>
              <button type="button" :disabled="exiting" @click="exitSession">
                <svg viewBox="0 0 24 24" aria-hidden="true"><path d="M9 4H4v16h5m0-8h12m-5-5 5 5-5 5"/></svg>
                {{ auth.user?.trial ? '退出体验' : '退出登录' }}
              </button>
            </div>
          </AppPopover>
        </template>
      </nav>
    </div>
  </header>
  <ExportDialog v-if="auth.isLoggedIn && (exportOpen || exportRequested)" @close="closeExport" />
</template>

<style scoped>
.app-header {
  position: sticky;
  top: 0;
  z-index: 20;
  border-bottom: 1px solid color-mix(in srgb, var(--line) 65%, transparent);
  background: var(--header-bg);
  backdrop-filter: blur(18px) saturate(1.15);
}
.header-inner {
  position: relative;
  box-sizing: border-box;
  max-width: var(--journey-width);
  min-height: var(--header-height);
  margin: auto;
  padding: 0 var(--journey-gutter);
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: clamp(12px, 3vw, 40px);
}
.header-leading,
.header-actions,
.brand,
.top-link { display: flex; align-items: center; }
.header-leading { min-width: 0; gap: 10px; }
/* 品牌恒定最左；返回槽位在品牌右侧固定宽度，有无返回都不产生视觉空洞或位移 */
.header-back, .header-back-slot { flex: none; width: 112px; }
.header-back { justify-content: flex-start; margin-inline-start: 2px; }
.brand { gap: 8px; color: var(--accent); }
.brand-mark { width: 29px; height: 29px; flex: none; }
.brand-copy { display: flex; align-items: center; gap: 10px; }
.brand-copy strong { color: var(--ink); font: italic 700 30px/1 Georgia, var(--font-serif); letter-spacing: -.6px; }
.brand-copy small { color: var(--muted); font: 500 12px/1 var(--font-sans); letter-spacing: .12em; }
.header-actions { gap: clamp(2px, 1.45vw, 22px); font-size: 15px; }
.top-link {
  position: relative; justify-content: center; gap: 7px; min-height: 44px;
  padding: 8px; color: var(--ink-2); font-weight: 500;
}
.top-link svg { width: 19px; height: 19px; }
.top-link:hover { color: var(--accent-deep); }
.top-link[aria-current] { color: var(--ink); font-weight: 650; }
.top-link[aria-current]::after {
  content: ""; position: absolute; width: 66%; height: 3px;
  bottom: calc((44px - var(--header-height)) / 2); background: var(--accent);
  border-radius: 2px; z-index: 1;
}
.settings-link { margin-inline-start: 4px; }
.account { position: relative; margin-inline-start: 5px; }
.account :deep(.popover-trigger) { width: 40px; height: 40px; padding: 0; border: 1px solid color-mix(in srgb, var(--accent) 16%, var(--line)); border-radius: 50%; background: var(--accent-soft); color: var(--accent-deep); }
.account-menu { display: grid; gap: 3px; }
.menu-identity { display: flex; align-items: center; gap: 10px; min-width: 0; }
.menu-identity div { min-width: 0; overflow-wrap: anywhere; }
.menu-identity strong { display: block; font: 600 16px/1.5 var(--font-sans); }
.menu-identity small { color: var(--muted); font: var(--type-meta); }
.account-trigger-label { position: absolute; width: 1px; height: 1px; overflow: hidden; clip-path: inset(50%); white-space: nowrap; }
.account-menu a,
.account-menu button { display: flex; align-items: center; min-height: 40px; padding: 8px 11px; border: 0; border-radius: 9px; background: none; text-align: left; color: var(--ink-2); font: 500 14px/1.5 var(--font-sans); }
.account-menu :is(a, button):is(:hover, :focus-visible) { background: var(--bg-soft); color: var(--ink); }
.account-menu::before,
.account-menu button:last-child::before { content: ''; height: 1px; background: var(--line); }
.account-menu button:last-child { position: relative; margin-top: 10px; }
.account-menu button:last-child::before { position: absolute; inset: -6px 0 auto; }
@media (max-width: 955px) {
  .header-inner { gap: 8px; }
  .header-leading { gap: 4px; }
  .header-back { width: 40px; }
  .header-back :deep(span) { display:none; }
  .header-back-slot { display: none; }
  .header-back { margin-inline-start: 0; }
  .brand-copy small { display: none; }
  .brand-copy strong { font-size: 22px; }
  .brand-mark { width: 30px; height: 30px; }
  .top-link { padding-inline: 9px; }
}
@media (max-width: 760px) {
  .top-link { gap: 0; padding-inline: 10px; font-size: 0; }
  .top-link svg { width: 18px; height: 18px; }
  .header-actions { margin-left: auto; }
}
@media (max-width: 480px) {
  .brand-copy { display: none; }
  .brand { gap: 0; }
}
@media (max-width: 360px) {
  .header-back, .header-back-slot { width: 36px; }
  .brand-mark { width: 26px; height: 26px; }
  .header-actions { gap: 2px; }
  .top-link { padding-inline: 8px; }
  .account { margin-inline-start: 2px; }
  .account :deep(.popover-trigger) { width: 36px; height: 36px; }
}
.account-menu svg { width:18px; height:18px; margin-right:12px; stroke:currentColor; fill:none; stroke-width:1.6; stroke-linecap:round; stroke-linejoin:round; }
</style>
