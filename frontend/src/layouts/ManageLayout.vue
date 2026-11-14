<script setup lang="ts">
import { computed, onBeforeUnmount, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElDrawer } from 'element-plus'
import TimelinePreview from '@/modules/timeline/components/TimelinePreview.vue'
import AppHeader from '@/shared/components/AppHeader.vue'

const route = useRoute()
const router = useRouter()
const breakpoint = matchMedia('(min-width: 1180px)')
const wide = ref(breakpoint.matches)
const previewOpen = ref(false)
const navigationOpen = ref(false)
const diaryEditor = computed(() => route.name === 'manage-diary-new' || route.name === 'manage-diary-edit')
function onResize(event: MediaQueryListEvent) { wide.value = event.matches; previewOpen.value = event.matches && diaryEditor.value }
breakpoint.addEventListener('change', onResize)
onBeforeUnmount(() => breakpoint.removeEventListener('change', onResize))
watch(() => route.path, () => {
  previewOpen.value = wide.value && diaryEditor.value
  navigationOpen.value = false
}, { immediate: true })

const menu = [
  { path: '/manage/diaries', label: '日记' },
  { path: '/manage/study-records', label: '学习记录' },
  { path: '/manage/events', label: '重要事件' },
  { path: '/manage/years', label: '年度资料' },
  { path: '/manage/data', label: '导出记录' },
]

function openDay(date: string) {
  void router.push('/timeline/day/' + date)
}
</script>

<template>
  <AppHeader managing />
  <div class="manage-layout" :class="{ 'with-preview': wide && diaryEditor && previewOpen }">
    <aside class="manage-side">
      <div class="manage-label"><span class="folio-kicker">我的年鉴</span><p>整理我的记录</p></div>
      <button type="button" class="quiet-button mobile-menu" aria-controls="manage-navigation"
        :aria-expanded="navigationOpen" @click="navigationOpen = !navigationOpen">
        {{ route.meta.title }} <span aria-hidden="true">⌄</span>
      </button>
      <nav id="manage-navigation" class="side-menu" :class="{ open: navigationOpen }" aria-label="整理导航">
        <RouterLink v-for="item in menu" :key="item.path" :to="item.path"
          :aria-current="route.path.startsWith(item.path) ? 'page' : undefined">{{ item.label }}</RouterLink>
      </nav>
    </aside>

    <main class="manage-main">
      <div v-if="diaryEditor" class="preview-tools">
        <button type="button" class="quiet-button" :aria-expanded="previewOpen" @click="previewOpen = !previewOpen">
          {{ previewOpen ? '收起时间线预览' : '查看效果' }}
        </button>
      </div>
      <RouterView v-slot="{ Component, route: current }">
        <component :is="Component" :key="current.path" />
      </RouterView>
    </main>

    <aside v-if="wide && diaryEditor && previewOpen" class="manage-preview" aria-label="时间线预览">
      <p class="folio-kicker">编辑时的年鉴</p>
      <h2>时间线预览</h2>
      <TimelinePreview @open-full="openDay" />
    </aside>
    <ElDrawer v-if="!wide && diaryEditor" v-model="previewOpen" size="min(350px, 100vw)" title="时间线预览" destroy-on-close>
      <TimelinePreview @open-full="openDay" />
    </ElDrawer>
  </div>
</template>

<style scoped>
.manage-layout { display: grid; grid-template-columns: var(--sidebar-w) minmax(0, 1fr); min-height: calc(100dvh - 66px); max-width: 1480px; margin: auto; }
.manage-layout.with-preview { grid-template-columns: var(--sidebar-w) minmax(0, 1fr) var(--preview-w); }
.manage-side { background: var(--bg-soft); border-right: 1px solid var(--line); padding: 24px 13px; }
.manage-label { padding: 0 8px 18px; }
.manage-label p { font: 600 20px var(--font-serif); margin-top: 6px; }
.side-menu { display: grid; gap: 3px; }
.side-menu a { display: flex; align-items: center; min-height: 42px; padding: 7px 12px; border-radius: 7px; color: var(--ink-2); }
.side-menu a[aria-current], .side-menu a:hover { background: var(--accent-soft); color: var(--accent-deep); }
.side-menu a[aria-current] { font-weight: 600; }
.manage-main { min-width: 0; padding: 25px clamp(14px, 3vw, 32px) 55px; }
.preview-tools { display: flex; justify-content: flex-end; margin-bottom: 8px; }
.manage-preview { align-self: start; position: sticky; top: 66px; max-height: calc(100dvh - 66px); overflow: auto; padding: 23px 17px; background: var(--bg-soft); border-left: 1px solid var(--line); }
.manage-preview h2 { font: 600 22px var(--font-serif); margin: 6px 0 13px; }
.mobile-menu { display: none; }
@media (max-width: 800px) {
  .manage-layout { display: block; }
  .manage-side { border-right: 0; border-bottom: 1px solid var(--line); padding: 10px 14px; }
  .manage-label { display: none; }
  .mobile-menu { display: inline-flex; }
  .side-menu { display: none; }
  .side-menu.open { display: grid; grid-template-columns: repeat(auto-fit, minmax(105px, 1fr)); margin-top: 8px; }
  .manage-main { padding-top: 14px; }
}
</style>
