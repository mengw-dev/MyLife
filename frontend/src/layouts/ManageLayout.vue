<script setup lang="ts">
import { useReadingModes } from '@/modules/yearbook/readingModes'
import { isCatalogView } from '@/modules/library/catalog'
import ReadingLight from '@/shared/components/ReadingLight.vue'
import '@/styles/workspace.css'
import { computed, onScopeDispose, provide, ref, shallowRef, watch, type ComputedRef } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElDrawer } from 'element-plus'
import TimelinePreview from '@/modules/timeline/components/TimelinePreview.vue'
import { editorPreviewKey, openDiaryPreviewKey } from '@/modules/timeline/composables/editorPreview'
import type { TimelineEdit } from '@/modules/timeline/utils/preview'
import AppHeader from '@/shared/components/AppHeader.vue'
import { useAuthStore } from '@/stores/auth'
import { cloudDiaryAvailable } from '@/modules/diary/api/diaryDraft.api'

const route = useRoute()
const router = useRouter()
const auth = useAuthStore()
const editor = shallowRef<ComputedRef<TimelineEdit> | null>(null)
provide(editorPreviewKey, editor)
const edit = computed(() => editor.value?.value)
const railQuery = window.matchMedia('(min-width:1200px)')
const wide = ref(railQuery.matches)
function resizePreview() {
  wide.value = railQuery.matches
  if (wide.value) previewOpen.value = false
}
railQuery.addEventListener('change', resizePreview)
onScopeDispose(() => railQuery.removeEventListener('change', resizePreview))
const previewOpen = ref(false)
provide(openDiaryPreviewKey, () => { if (!wide.value && edit.value) previewOpen.value = true })
const reading = useReadingModes()
const catalog = computed(() => route.name === 'library' && isCatalogView(route.query, reading.modes.library))
const library = computed(() => route.path.startsWith('/manage/library'))
const diaryEditor = computed(() => ['library-new','library-edit'].includes(String(route.name)))
const organizeList = computed(() => ['manage-events','manage-study'].includes(String(route.name)))
const destinations = computed(() => [
  { name: 'library', label: '记录库' },
  { name: 'manage-years', label: '回顾' },
  ...(cloudDiaryAvailable && auth.user && !auth.user.trial ? [{ name: 'diary-drafts', label: '云草稿' }] : []),
])
const reviewing = computed(() => ['manage-months', 'manage-years'].includes(String(route.name)))
function workspaceDestination(name: string) {
  if (name === 'manage-years' && route.name === 'library') {
    return { name, query: { fromCatalog: route.fullPath } }
  }
  if (name === 'library' && reviewing.value && typeof route.query.fromCatalog === 'string'
    && (route.query.fromCatalog === '/manage/library' || route.query.fromCatalog.startsWith('/manage/library?'))) {
    const target = router.resolve(route.query.fromCatalog)
    if (target.name === 'library') return target.fullPath
  }
  if (name === 'manage-years' && reviewing.value) return route.fullPath
  return { name }
}
const section = computed(() => {
  if (route.name === 'diary-drafts') return route.name
  return ['manage-months', 'manage-years'].includes(String(route.name)) ? 'manage-years' : 'library'
})
watch(() => route.path, () => { previewOpen.value = false })
watch(() => !!edit.value, active => { if (!active) previewOpen.value = false })
</script>

<template>
  <div class="manage-shell" :class="{ 'catalog-shell': catalog }">
    <ReadingLight />
    <AppHeader managing />
    <div :class="catalog ? 'yearbook-frame' : ['manage-layout', { organizing:organizeList }]">
      <nav v-show="route.name === 'library' || route.name === 'diary-drafts' || reviewing" class="workspace-nav" aria-label="记录库工作区">
        <RouterLink v-for="item in destinations" :key="item.name" :to="workspaceDestination(item.name)"
          :aria-current="item.name === section ? 'page' : undefined">{{ item.name === 'library' && reviewing ? '返回记录库' : item.label }}</RouterLink>
        <div v-if="route.name === 'library'" v-show="catalog" id="catalog-tools"></div>
        <div v-if="route.name === 'library'" id="catalog-actions"></div>
      </nav>
      <div class="manage-columns" :class="{ 'review-editing': edit && wide && edit.level !== 'day' }">
      <main id="main-content" class="manage-main" :class="{ secondary: !library, 'organize-list': organizeList, 'editor-scroll': diaryEditor }">
        <div v-if="edit && !wide && !diaryEditor" class="preview-tools">
          <button type="button" class="quiet-button" :aria-expanded="previewOpen" @click="previewOpen = !previewOpen">
            {{ previewOpen ? '收起时间线预览' : '查看效果' }}
          </button>
        </div>
        <RouterView v-slot="{ Component, route: current }">
          <component v-if="current.name === 'manage-note-new'"
            :is="Component" :key="current.path + ':' + current.query.draft" />
          <component v-else :is="Component" :key="current.path.startsWith('/manage/library') ? 'library' : current.path" />
        </RouterView>
      </main>
      <aside v-if="edit && wide" class="preview-rail" aria-label="年鉴预览">
        <TimelinePreview :edit="edit" heading="年鉴预览" />
      </aside>
      </div>

      <ElDrawer v-if="edit && !wide" v-model="previewOpen" size="min(350px, 100vw)" title="年鉴预览" destroy-on-close>
        <TimelinePreview :edit="edit" />
      </ElDrawer>
    </div>
  </div>
</template>

<style scoped>
.manage-shell { isolation: isolate; }
.manage-main.secondary { width:100%; max-width:1120px; margin:0 auto; }
.workspace-nav { display:flex; align-items:center; gap:clamp(14px,2vw,28px); margin-bottom:16px; }
.workspace-nav > a { display:inline-flex; align-items:center; min-height:44px; border-bottom:2px solid transparent; color:var(--muted); font:500 15px/1.4 var(--font-sans); }
.workspace-nav > a[aria-current] { color:var(--accent-deep); border-color:var(--accent); font-weight:650; }
#catalog-actions { margin-left:auto; display:flex; align-items:center; gap:12px; }
@media (max-width:720px) {
  .workspace-nav { gap:16px; margin-bottom:12px; }
  .workspace-nav > a { font-size:14px; }
  #catalog-actions { display:none; }
}
.workspace-nav a:hover { color:var(--ink); }
.secondary :deep(.page-head) { padding-bottom:14px; border-bottom:1px solid var(--line); align-items:center; flex-wrap:wrap; }
.secondary :deep(.page-head .page-title) { font:600 clamp(28px,3.2vw,38px)/1.3 var(--font-serif); letter-spacing:-.035em; }
.secondary :deep(.page-head .el-button) { min-height:38px; }
.secondary :deep(.filter-bar) { padding:0; background:transparent; border:0; }
.secondary :deep(:is(.diary-list, .record-list, .event-list, .note-list)) {
  display:grid; grid-template-columns:minmax(0,1fr); align-content:start; gap:0;
  padding:6px clamp(14px,2.3vw,32px);
  overflow-wrap:anywhere;
  background:var(--surface); border:1px solid var(--line);
  border-radius:var(--radius-card); box-shadow:var(--shadow-card);
}
.secondary :deep(:is(.diary-card, .record-card, .event-card, .note-item)) {
  align-items:center; padding:20px 2px;
  border:0; border-bottom:1px solid var(--line); border-radius:0;
  background:transparent; box-shadow:none;
}
.secondary :deep(:is(.diary-card, .record-card, .event-card, .note-item):last-child) { border-bottom:none; }
.secondary :deep(:is(.card-title, .note-title)) { font:600 clamp(18px,1.6vw,22px)/1.45 var(--font-serif); }
.secondary :deep(.card-main) { display:flex; flex-direction:column; align-items:start; gap:5px; }
.secondary :deep(.diary-card .card-meta) { order:-1; color:var(--warm); margin:0; font:var(--type-meta); }
.secondary :deep(.card-main p) { margin:0; }
.secondary :deep(.cover-thumb) { width:clamp(108px,14vw,176px); aspect-ratio:1.55; border-radius:12px; object-fit:cover; }
.secondary :deep(:is(.stage-card, .media-card)) { box-shadow: none; }
.manage-main.secondary :deep(:is(
  .diary-card, .record-card, .event-card, .note-item, .stage-card, .media-card
):is(:hover, :focus-visible, :has(:focus-visible))) {
  border-color: var(--accent);
  background: color-mix(in srgb, var(--accent-soft) 26%, var(--surface));
  box-shadow: none;
  transform: none;
}
.secondary :deep(.card-excerpt) { display:-webkit-box; -webkit-line-clamp:3; -webkit-box-orient:vertical; overflow:hidden; }
.organizing .workspace-nav { margin-bottom:14px; }
.manage-main.organize-list { max-width:1000px; }
.organize-list :deep(:is(.record-list,.event-list,.diary-list)) { margin-top:0; align-content:start; }
.organize-list :deep(.filter-bar) { margin:0 0 12px; }
.organize-list :deep(.card-main) { flex:1; min-width:0; }
@media(max-width:580px) {
  .secondary :deep(:is(.diary-card,.record-card,.event-card)) { flex-direction:column; align-items:stretch; gap:8px; }
  .secondary :deep(.cover-thumb) { width:100%; max-height:180px; }
  .secondary :deep(.record-actions) { align-self:flex-end; }
  .secondary :deep(.note-item .record-actions) { align-self:flex-start; }
}

.manage-layout {max-width:var(--journey-width);margin:auto;padding:14px var(--journey-gutter) 32px;min-width:0}
.preview-tools {text-align:right}.manage-main{min-width:0}
.manage-columns { --editor-tools:56px; display:flex; flex-direction:column; min-height:0; flex:1; gap:20px; }
.preview-rail { display:none; }
@media (min-width:1200px) {
  .manage-columns:has(.preview-rail) { flex-direction:row; align-items:stretch; }
  .manage-columns:has(.preview-rail) .manage-main { flex:1; min-width:0; }
  .preview-rail { display:flex; flex-direction:column; gap:10px; flex:none; align-self:start; width:clamp(305px,25vw,360px); box-shadow:var(--shadow-card); max-height:100%; min-height:0; overflow:auto; padding:16px; border:1px solid var(--line); border-radius:16px; background:var(--surface); }
  .manage-main.secondary.editor-scroll { overflow:auto; overscroll-behavior-y:contain; scrollbar-gutter:stable; }
  .manage-columns:has(.preview-rail) .preview-tools { display:none; }
}
@media (min-width:721px) and (min-height:620px) {
  .manage-shell {
    height:100dvh;
    display:grid;
    grid-template-rows:auto minmax(0,1fr);
  }
  .manage-layout {
    display:flex;
    flex-direction:column;
    width:100%;
    min-height:0;
    margin-block:0;
    padding-bottom:16px;
  }
  .workspace-nav, .preview-tools { flex:none; }
  .manage-main {
    display:flex;
    flex-direction:column;
    flex:1;
    min-height:0;
  }
}
@media(min-width:1200px) {
  .manage-columns:has(.editor-scroll) {
    --preview-width:clamp(300px,25vw,360px);
    width:100%; max-width:calc(880px + var(--preview-width) + 20px); margin-inline:auto;
  }
  .manage-columns:has(.editor-scroll .library:not(.collapsed)) { max-width:none; }
  .manage-columns:has(.editor-scroll) .preview-rail {
    width:var(--preview-width); margin-top:var(--editor-tools); max-height:calc(100% - var(--editor-tools));
    padding:clamp(14px,1.4vw,20px); border-radius:var(--radius-card); scrollbar-width:thin;
  }
  .manage-main.secondary.editor-scroll { max-width:880px; }
}
@media (min-width:1200px) {
  .review-editing { --review-tools-height: 104px; }
  .review-editing :deep(.workspace-heading) { min-height:44px; margin-bottom:8px; }
  .review-editing :deep(.review-period-bar) { min-height:44px; margin-bottom:8px; }
  .review-editing .preview-rail {
    margin-top:var(--review-tools-height);
    max-height:calc(100% - var(--review-tools-height));
    padding:20px;
    border-radius:var(--radius-card);
  }
}
.catalog-shell {
  display:grid;
  grid-template-rows:auto minmax(0,1fr);
  height:100dvh;
  min-height:calc(var(--header-height) + 515px);
}
.yearbook-frame .workspace-nav { margin-bottom:var(--book-gap); gap:clamp(10px,1.5vw,24px); }
.yearbook-frame .workspace-nav > a { white-space:nowrap; }
#catalog-tools { flex:1; min-width:0; }
@media(max-width:899px) { #catalog-tools { display:none; } }
@media(min-width:900px) and (max-width:1100px) {
  .yearbook-frame .workspace-nav, .yearbook-frame #catalog-actions { gap:8px; }
  .yearbook-frame #catalog-actions :deep(.primary-link) { padding-inline:8px; }
}
.yearbook-frame .manage-columns {
  display:grid;
  grid-template-columns:minmax(0,1fr);
  grid-template-rows:subgrid;
  grid-row:2 / 4;
  gap:0;
}
.yearbook-frame .manage-main { display:contents; }
@media(max-width:720px) {
  .yearbook-frame .workspace-nav { gap:12px; }
  .yearbook-frame #catalog-actions { display:flex; }
  .yearbook-frame #catalog-actions :deep(.primary-link) { display:none; }
}
</style>
