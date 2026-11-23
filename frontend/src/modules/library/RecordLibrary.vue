<script setup lang="ts">
import { computed, nextTick, onMounted, ref, watch } from 'vue'
import { useRoute, useRouter, type LocationQueryRaw } from 'vue-router'
import { useAuthStore } from '@/stores/auth'
import { useTimelineStore } from '@/modules/timeline/stores/timeline'
import { useResource } from '@/shared/composables/useResource'
import { todayKey, validDateKey } from '@/shared/utils/date'
import { itemKey, readLibrary, type LibraryItem } from './library'
import { ENTRY_LABELS, ENTRY_TYPES } from '@/modules/timeline/types/timeline'
import RecordKind from '@/shared/components/RecordKind.vue'
import ResourceState from '@/shared/components/ResourceState.vue'

const route = useRoute(), router = useRouter(), auth = useAuthStore(), timeline = useTimelineStore()
const keyword = computed(() => String(route.query.q || ''))
const type = computed(() => String(route.query.types || ''))
const page = computed(() => Math.max(1, Number(route.query.page) || 1))
const term = ref(keyword.value)
watch(keyword, value => { term.value = value })
const collapsed = ref(false)
const hideCatalogButton = ref<HTMLButtonElement>()
const showCatalogButton = ref<HTMLButtonElement>()
async function toggleCatalog() {
  collapsed.value = !collapsed.value
  await nextTick()
  const button = collapsed.value ? showCatalogButton.value : hideCatalogButton.value
  button?.focus({ preventScroll: true })
}
const editor = computed(() => route.name !== 'library')
let catalogScroll = 0
async function returnToCatalog() {
  const failure = await navigateToCatalog({...route.query,item:undefined,focusDate:undefined})
  if (!failure) requestAnimationFrame(() => window.scrollTo({top:catalogScroll}))
}
const filterActive = computed(() => !!keyword.value || !!type.value)
const { data, loading, error, retry } = useResource(() => {
  void timeline.revision
  return readLibrary(keyword.value, type.value, page.value)
})
const rows = computed(() => data.value?.records || [])
const months = computed(() => {
  const groups = new Map<string, LibraryItem[]>()
  for (const row of rows.value) {
    const key = row.date.slice(0, 7)
    const group = groups.get(key)
    if (group) group.push(row)
    else groups.set(key, [row])
  }
  return groups
})
const closedMonths = ref(new Set<string>())
function toggleMonthGroup(key: string) {
  if (closedMonths.value.has(key)) closedMonths.value.delete(key)
  else closedMonths.value.add(key)
}
watch([keyword, type], () => closedMonths.value.clear())
const selected = computed(() => {
  const row = rows.value.find(r => itemKey(r) === route.query.item)
  if (row) return row
  const date = route.query.focusDate, key = route.query.item
  if (typeof date === 'string' && validDateKey(date) && typeof key === 'string' && /^diary-[0-9]+$/.test(key)) {
    return {id:key.slice(6),date,type:'diary' as const,title:null,snippet:''}
  }
  return rows.value.find(r => r.date <= todayKey()) || rows.value[0]
})
const storageKey = 'mylife.library.' + auth.user?.id
function navigateToCatalog(query: LocationQueryRaw) { return router.push({name:'library',query}) }
function applyCatalogFilters(q: string, types: string) { void navigateToCatalog({q:q.trim() || undefined, types:types || undefined}) }
async function selectRecord(item: LibraryItem) {
  catalogScroll = window.scrollY
  const failure = await navigateToCatalog({...route.query,focusDate:undefined,item:itemKey(item)})
  if (!failure && matchMedia('(max-width:720px)').matches) window.scrollTo({top:0})
}
function changePage(value: number) { void navigateToCatalog({...route.query,page:String(value),item:undefined}) }
watch(() => [route.name,route.fullPath], () => {
  if (route.name !== 'library') return
  try { sessionStorage.setItem(storageKey, JSON.stringify(route.query)) } catch { /* Optional navigation memory. */ }
})
onMounted(() => {
  if (route.name !== 'library' || Object.keys(route.query).length) return
  try {
    const saved = JSON.parse(sessionStorage.getItem(storageKey) || '{}')
    if (saved && typeof saved === 'object' && Object.keys(saved).length) void router.replace({name:'library',query:saved})
  } catch { /* Start from the newest records. */ }
})
</script>
<template>
  <section class="library" :class="{collapsed,detail:!!route.query.item || editor}">
    <aside class="catalog" id="record-catalog" aria-label="记录目录">
      <div class="catalog-heading"><h1>我的记录</h1>
        <button ref="hideCatalogButton" type="button" class="catalog-fold" aria-label="收起目录" title="收起目录" aria-controls="record-catalog" :aria-expanded="true" @click="toggleCatalog">
          <svg viewBox="0 0 20 20" width="18" height="18" aria-hidden="true" fill="none" stroke="currentColor" stroke-width="1.5"><rect x="2" y="3" width="16" height="14" rx="2"/><path d="M8 3v14m6-10-3 3 3 3"/></svg>
        </button><RouterLink v-if="!editor" class="primary-link" :to="{name:'library-new',query:route.query}">写一条</RouterLink></div>
      <form class="lookup" @submit.prevent="applyCatalogFilters(term,type)">
        <input aria-label="搜索记录" v-model="term" type="search" maxlength="200" placeholder="搜索记录" @search="applyCatalogFilters(term,type)"><button>搜索</button>
      </form>
      <div class="tools"><label>类型
        <select aria-label="记录类型" :value="type" @change="applyCatalogFilters(term,($event.target as HTMLSelectElement).value)">
          <option value="">全部</option><option v-for="kind in ENTRY_TYPES" :key="kind" :value="kind">{{ ENTRY_LABELS[kind] }}</option>
        </select></label>
        <details><summary>整理选项</summary><nav><RouterLink to="/search">搜索全部内容</RouterLink><RouterLink to="/manage/diaries">日记高级筛选</RouterLink><RouterLink to="/manage/study-records">整理学习记录</RouterLink><RouterLink to="/manage/events">整理重要事件</RouterLink></nav></details>
      </div>

      <ResourceState :loading="loading" :error="error" @retry="retry">
        <div class="catalog-records" role="region" aria-label="按月浏览记录" tabindex="0">
          <section v-for="[key, items] in months" :key="key" class="month">
            <h2><button type="button" class="month-toggle" :aria-expanded="!closedMonths.has(key)" :aria-controls="'month-'+key" @click="toggleMonthGroup(key)">
              <span>{{ key.slice(0,4) }} 年 {{ Number(key.slice(5)) }} 月</span>
              <span class="chevron" aria-hidden="true">›</span>
            </button></h2>
            <div :id="'month-'+key" v-show="!closedMonths.has(key)">
              <button v-for="item in items" :key="itemKey(item)" class="row" :aria-pressed="!!selected && itemKey(selected)===itemKey(item)" @click="selectRecord(item)">
                <time :datetime="item.date">{{ item.date.slice(8) }}</time>
                <span><b>{{ item.title || ENTRY_LABELS[item.type] }} <em v-if="item.date > todayKey()">计划</em></b><small><RecordKind :type="item.type" /> {{ item.snippet }}</small></span>
              </button>
            </div>
          </section>
          <div v-if="!rows.length" class="empty"><p>{{ filterActive ? '没有符合条件的记录' : page > 1 ? '这一页已没有记录' : '还没有记录' }}</p>
            <button v-if="filterActive || page>1" @click="applyCatalogFilters('','')">{{ filterActive ? '清除筛选' : '回到首页' }}</button>
            <RouterLink v-else :to="{name:'library-new'}">写下第一篇日记</RouterLink></div>
        </div>
        <nav v-if="data && data.pages>1" class="pages"><button :disabled="page<=1" @click="changePage(page-1)">上一页</button><span>{{ page }} / {{ data.pages }}</span><button :disabled="page>=data.pages" @click="changePage(page+1)">下一页</button></nav>
      </ResourceState>
    </aside>
    <div class="sheet">
      <div class="sheet-nav" :class="{ 'catalog-open': !collapsed }"><button v-if="collapsed" ref="showCatalogButton" class="desktop-only" aria-controls="record-catalog" :aria-expanded="!collapsed" @click="toggleCatalog">› 展开目录</button>
        <button class="mobile-back" @click="returnToCatalog">← 目录</button>
        <RouterLink v-if="!editor && collapsed" class="desktop-only primary-link" :to="{name:'library-new',query:route.query}">写一条</RouterLink>
      </div>
      <RouterView v-slot="{Component}"><component :is="Component" :key="editor ? route.path : 'reader'" v-bind="editor ? {} : { item:selected }" @removed="retry" /></RouterView>
    </div>
  </section>
</template>
<style scoped>
.library { display:grid; grid-template-columns:clamp(280px,29%,370px) minmax(0,1fr); align-items:start; gap:clamp(16px,2.2vw,32px); }
.library.collapsed { grid-template-columns:minmax(0,1fr); }
.collapsed .catalog { display:none; }
.catalog { min-width:0; position:sticky; top:78px; max-height:max(320px,calc(100dvh - 180px)); overflow:auto; scrollbar-width:thin; border:1px solid var(--line); border-radius:14px; background:var(--surface); padding:18px; }
.catalog-heading,.lookup,.tools,.pages,.sheet-nav { display:flex; align-items:center; gap:10px; }
.catalog-heading,.tools,.pages,.sheet-nav { justify-content:space-between; }
.catalog-heading { margin-bottom:16px; }
h1 { font:500 24px/1.3 var(--font-serif); }
.lookup { background:var(--bg); border:1px solid var(--line-strong); padding:0 6px 0 10px; border-radius:8px; }
.lookup input { flex:1; min-width:0; border:0; background:transparent; color:var(--ink); font:inherit; padding:10px 0; }
button,summary { border:0; background:transparent; font:inherit; color:var(--accent-deep); cursor:pointer; padding:6px; }
button:disabled { opacity:.5; }
.tools,.pages { flex-wrap:wrap; font-size:13px; color:var(--muted); margin:12px 0; }
.tools label { display:flex; align-items:center; gap:6px; }
.tools select { font:inherit; padding:5px; color:var(--ink); background:var(--surface); border:1px solid var(--line); border-radius:6px; }
.tools details[open] { flex-basis:100%; }
.tools nav { display:grid; grid-template-columns:repeat(2,minmax(0,1fr)); gap:4px; background:var(--bg-soft); border-radius:8px; padding:8px; }
.tools a { padding:6px; color:var(--accent-deep); }
.month { border-top:1px solid var(--line); padding:5px 0; }
.month h2 { margin:0; }
.month-toggle { display:flex; align-items:center; justify-content:space-between; width:100%; min-height:40px; color:var(--ink-2); font:600 13px var(--font-sans); }
.chevron { font:20px/1 var(--font-sans); }
[aria-expanded=true] .chevron { transform:rotate(90deg); }
.row { display:grid; width:100%; grid-template-columns:24px minmax(0,1fr); gap:8px; align-items:baseline; padding:10px 8px; border-radius:7px; text-align:left; color:var(--ink); }
.row:hover,.month-toggle:hover { background:var(--bg-soft); }
.row[aria-pressed=true] { background:var(--accent-soft); box-shadow:inset 3px 0 var(--accent); }
.row b,.row small { display:block; white-space:nowrap; overflow:hidden; text-overflow:ellipsis; }
.row b { margin-bottom:4px; font:580 15px/1.6 var(--font-sans); }
.row time,.row small { color:var(--muted); font-size:13px; }
.row em { color:var(--accent-deep); font:12px var(--font-sans); }
.empty { padding:16px 0; }
.sheet { width:100%; min-width:0; max-width:940px; margin:0 auto; }
.sheet-nav { padding-bottom:12px; margin-bottom:18px; border-bottom:1px solid var(--line); font-size:13px; }
.catalog-fold { display:grid; place-items:center; width:36px; height:36px; border-radius:6px; color:var(--muted); margin-left:auto; }
.catalog-fold:hover { background:var(--bg-soft); }
.sheet-nav.catalog-open,.mobile-back { display:none; }
@media (min-width:721px) and (min-height:620px) {
  .library { flex:1; min-height:0; grid-template-rows:minmax(0,1fr); }
  .catalog, .sheet { display:flex; flex-direction:column; min-height:0; max-height:100%; }
  .catalog { position:static; overflow:visible; }
  .catalog > :not(.catalog-records), .sheet-nav { flex:none; }
  .catalog-records, .sheet :deep(.library-reading) {
    min-height:0;
    overflow:auto;
    overscroll-behavior-y:contain;
    scrollbar-gutter:stable;
  }
  .catalog-records { scroll-padding-block-start:42px; }
  .month h2 { position:sticky; top:0; z-index:1; background:var(--surface); }
  .sheet { align-self:stretch; }
}
@media (max-height:619px) {
  .catalog { position:static; max-height:none; overflow:visible; }
}
@media(max-width:720px) {
  .library,.library.collapsed { display:block; }
  .catalog,.collapsed .catalog { display:block; position:static; max-height:none; overflow:visible; }
  .sheet,.detail .catalog,.sheet-nav .desktop-only { display:none; }
  .detail .sheet,.mobile-back { display:block; }
  .sheet-nav.catalog-open { display:flex; }
  .catalog-fold { display:none; }
}
</style>
