<script setup lang="ts">
import { computed } from 'vue'
import type { IndexLeaf } from '@/modules/yearbook/indexLeaves'
import DayContents from '@/modules/yearbook/components/DayContents.vue'
import RecordActions from '@/shared/components/RecordActions.vue'
import RecordKind from '@/shared/components/RecordKind.vue'
import { ENTRY_LABELS } from '@/shared/types/entry'
import { useBookmarks } from '@/modules/yearbook/reading'
import { groupCatalog, bookPage } from './catalog'
import { itemKey, type LibraryItem } from './library'

const props = defineProps<{
  rows: LibraryItem[]
  leaves: IndexLeaf<LibraryItem>[]
  expanded: Set<string>
  busy: boolean
  pageOf: (date: string) => number
  indexLoading: boolean
  indexError: boolean
}>()
defineEmits<{ toggle: [date: string]; edit: [row: LibraryItem]; remove: [row: LibraryItem]; select: [row: LibraryItem]; retryIndex: [] }>()
const leaves = computed(() => props.leaves.map(leaf => groupCatalog(leaf.rows)))
const byDate = computed(() => {
  const days = new Map<string, LibraryItem[]>()
  for (const row of props.rows) {
    const items = days.get(row.date) ?? []
    items.push(row)
    days.set(row.date, items)
  }
  return days
})
const { data, error, retry } = useBookmarks()
const folded = computed(() => new Set(data.value?.map(itemKey)))
</script>

<template>
  <div v-for="(years, side) in leaves" :key="side" class="book-index">
    <div class="index-heading">
      <button v-if="!side && error" type="button" class="index-status" @click="retry">重试读取折页</button>
      <span v-else>日期与篇目</span>
      <button v-if="!side && indexError" type="button" class="index-status" title="书页编号读取失败" @click="$emit('retryIndex')">
        重试页码
      </button>
      <span v-else-if="indexLoading" role="status">在整理书页…</span>
      <span v-else class="folio-heading">书页</span>
    </div>
    <section v-for="[year, months] in years" :key="year" class="year">
      <div>
        <section v-for="[month, days] in months" :key="month">
          <h2>{{ year }} 年 {{ Number(month.slice(5)) }} 月</h2>
          <div>
            <div v-for="[date, records] in days" :key="date" class="date-group">
              <time :datetime="date">{{ date.slice(8) }}</time>
              <div>
                <template v-for="(row, index) in records" :key="itemKey(row)">
                  <div v-show="!index || expanded.has(date)" class="catalog-line">
                    <RouterLink :to="bookPage(row, date, $route.fullPath, true)" :data-key="itemKey(row)"
                      @click="$emit('select', row)">
                      <RecordKind :type="row.type" icon-only />
                      <span class="entry-title" :title="row.title || undefined">{{ row.title || ENTRY_LABELS[row.type] }}</span>
                      <svg v-if="row.coverMediaId || row.illustrationId" class="picture" viewBox="0 0 20 20" role="img" aria-label="有照片">
                        <rect x="2" y="3" width="16" height="14" rx="2"/>
                        <path d="M3 15l5-5 3 3 2-2 4 4"/><circle cx="13" cy="7" r="1.2"/>
                      </svg>
                      <i v-if="folded.has(itemKey(row))" class="fold" role="img" aria-label="已折页"></i>
                      <span class="leader" :class="{ shown: index === 0 && pageOf(date) > 0 }" aria-hidden="true"></span>
                    </RouterLink>
                    <DayContents v-if="!index" :date="date" :rows="byDate.get(date) ?? records" :expanded="expanded.has(date)"
                      @toggle="$emit('toggle', date)" />
                    <span class="folio">
                      <template v-if="index === 0 && pageOf(date) > 0">{{ pageOf(date) }}<small>页</small></template>
                    </span>
                    <RecordActions menu-only :busy="busy" @edit="$emit('edit', row)" @remove="$emit('remove', row)" />
                  </div>
                </template>
              </div>
            </div>
          </div>
        </section>
      </div>
    </section>
  </div>
</template>

<style scoped>
.book-index {
  --row-action-size: 36px;
  --row-gap: 6px;
  padding:0 3px;
}
.index-heading {
  height: 32px;
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
  margin-inline-end: calc(var(--row-action-size) + var(--row-gap) + 7px);
  color: var(--muted);
  font: var(--type-meta);
}
.index-status {
  min-height: 32px;
  padding-inline: 5px;
  border-radius: 6px;
  color: var(--accent-deep);
}
.index-status:is(:hover, :focus-visible) { background: var(--accent-soft); }

h2 { display:flex; align-items:center; margin:0; }
h2::after { content:''; height:1px; margin-left:18px; flex:1; background:var(--line); }
button { color:inherit; border:none; background:none; padding:4px 0; cursor:pointer; display:flex; align-items:center; gap:8px; }
h2 { font:600 20px/1.5 var(--font-serif); color:var(--warm); height:var(--index-month); padding:0; }
.date-group { display:grid; grid-template-columns:clamp(31px,3vw,46px) minmax(0,1fr); align-items:start; }
.date-group + .date-group { box-shadow:inset 0 1px var(--line); }
time { height:var(--index-line); display:flex; align-items:center; font:500 clamp(21px,1.9vw,26px)/1.2 var(--font-numeral); color:var(--muted); }
.catalog-line { position:relative; height:var(--index-line); display:flex; align-items:center; gap:var(--row-gap); }
.catalog-line a { color:var(--ink); display:flex; min-width:0; align-items:center; gap:7px; flex:1; height:100%; padding:0 7px; border-radius:7px; }
@media (hover:hover) {
  .catalog-line a:hover {
    background:color-mix(in srgb,var(--accent) 7%,transparent);
  }
}
.catalog-line a:focus-visible {
  outline:2px solid color-mix(in srgb,var(--accent) 80%,transparent);
  outline-offset:-2px;
}
.catalog-line a:active { background:color-mix(in srgb,var(--accent) 16%,transparent); }
.catalog-line a::after { content:''; position:absolute; inset:0; }
.catalog-line > :last-child { position:relative; }
.entry-title { min-width:0; white-space:nowrap; overflow:hidden; text-overflow:ellipsis; font:500 clamp(16px,1.4vw,19px)/1.55 var(--font-serif); overflow-wrap:anywhere; }
.picture { width:16px; height:16px; flex:none; stroke:currentColor; fill:none; stroke-width:1.5; color:var(--muted); }
.fold { width:10px; height:10px; flex:none; background:linear-gradient(45deg,var(--warm) 50%,transparent 51%); }
.leader { flex:1 1 0; min-width:0; display:flex; justify-content:flex-end; }
.leader.shown::after { content:''; width:100%; border-bottom:1px dotted var(--line-strong); transform:translateY(4px); }
.folio { flex:none; pointer-events:none; min-width:5.8ch; text-align:right; font:600 15px/1.5 var(--font-serif); font-variant-numeric:tabular-nums; color:var(--warm); white-space:nowrap; }
.folio small { margin-inline-start:3px; font:var(--type-meta); color:var(--muted); }
@media(pointer:coarse) {
  .book-index { --row-action-size: 44px; }
  .index-status, .catalog-line a { min-height:44px; }
}
@media(min-width:900px) and (max-width:1250px) {
  .catalog-line :deep(.day-contents .types) { display:none; }
}
@media(max-width:540px), (min-width:900px) and (max-width:1080px) {
  .book-index { --row-gap: 3px; padding-inline:0; }
  .date-group { grid-template-columns:29px minmax(0,1fr); }
  .catalog-line a { gap:4px; padding-inline:2px; }
  .index-heading { margin-inline-end:calc(var(--row-action-size) + var(--row-gap) + 2px); }
  .leader { flex-basis:0; }
  .leader.shown::after { display:none; }
  .folio { font-size:15px; min-width:4.8ch; }
}
</style>
