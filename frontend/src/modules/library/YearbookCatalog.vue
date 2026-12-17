<script setup lang="ts">
import { computed } from 'vue'
import RecordActions from '@/shared/components/RecordActions.vue'
import RecordKind from '@/shared/components/RecordKind.vue'
import { ENTRY_LABELS } from '@/shared/types/entry'
import { useBookmarks } from '@/modules/yearbook/reading'
import { groupCatalog, bookPage } from './catalog'
import { itemKey, type LibraryItem } from './library'

const props = defineProps<{
  rows: LibraryItem[]
  closed: Set<string>
  current?: string
  busy: boolean
  pageOf: (date: string) => number
  indexLoading: boolean
  indexError: boolean
}>()
defineEmits<{ edit: [row: LibraryItem]; remove: [row: LibraryItem]; toggle: [period: string]; select: [row: LibraryItem]; retryIndex: [] }>()
const years = computed(() => groupCatalog(props.rows))
const { data, error, retry } = useBookmarks()
const folded = computed(() => new Set(data.value?.map(itemKey)))
</script>

<template>
  <div class="book-index">
    <div class="index-heading">
      <button v-if="error" type="button" class="index-status" @click="retry">重试读取折页</button>
      <span v-else>按日期编排</span>
      <button v-if="indexError" type="button" class="index-status" title="书页编号读取失败" @click="$emit('retryIndex')">
        重试页码
      </button>
      <span v-else-if="indexLoading" role="status">在整理书页…</span>
      <span v-else class="folio-heading">书页</span>
    </div>
    <section v-for="[year, months] in years" :key="year" class="year">
      <h2>
        <button type="button" :aria-expanded="!closed.has(year)" @click="$emit('toggle', year)">
          {{ year }} <span>年</span><b aria-hidden="true">›</b>
        </button>
      </h2>
      <div v-if="!closed.has(year)">
        <section v-for="[month, days] in months" :key="month">
          <h3>
            <button type="button" :aria-expanded="!closed.has(month)" @click="$emit('toggle', month)">
              {{ Number(month.slice(5)) }} 月<b aria-hidden="true">›</b>
            </button>
          </h3>
          <div v-if="!closed.has(month)">
            <div v-for="[date, records] in days" :key="date" class="date-group">
              <time :datetime="date">{{ date.slice(8) }}</time>
              <div>
                <div v-for="(row, index) in records" :key="itemKey(row)" class="catalog-line">
                  <RouterLink :to="bookPage(row, date, $route.fullPath, true)" :data-key="itemKey(row)"
                    :aria-current="current === itemKey(row) ? 'true' : undefined" @click="$emit('select', row)">
                    <RecordKind :type="row.type" icon-only />
                    <span class="entry-title">{{ row.title || ENTRY_LABELS[row.type] }}</span>
                    <svg v-if="row.coverMediaId || row.illustrationId" class="picture" viewBox="0 0 20 20" role="img" aria-label="有照片">
                      <rect x="2" y="3" width="16" height="14" rx="2"/>
                      <path d="M3 15l5-5 3 3 2-2 4 4"/><circle cx="13" cy="7" r="1.2"/>
                    </svg>
                    <i v-if="folded.has(itemKey(row))" class="fold" role="img" aria-label="已折页"></i>
                    <span class="leader" :class="{ shown: index === 0 && pageOf(date) > 0 }" aria-hidden="true"></span>
                    <span class="folio">
                      <template v-if="index === 0 && pageOf(date) > 0">{{ pageOf(date) }}<small>页</small></template>
                    </span>
                  </RouterLink>
                  <RecordActions menu-only :busy="busy" @edit="$emit('edit', row)" @remove="$emit('remove', row)" />
                </div>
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
  width: min(100%, 760px);
  margin-inline: auto;
  padding: 0 10px 16px;
}
.index-heading {
  min-height: 28px;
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
.year + .year { margin-top: 14px; }
h2, h3 { display:flex; align-items:center; margin:0; }
h2::after { content:''; height:1px; margin-left:18px; flex:1; background:var(--line); }
button { color:inherit; border:none; background:none; padding:4px 0; cursor:pointer; display:flex; align-items:center; gap:8px; }
h2 button { font:600 clamp(27px,2.6vw,36px)/1.25 var(--font-serif); letter-spacing:.03em; }
h2 span { font-size:15px; }
h3 button { min-height:34px; color:var(--warm); font:600 16px/1.4 var(--font-serif); }
h2 button:hover, h3 button:hover { color:var(--accent-deep); }
button b { font:17px/1 var(--font-sans); color:var(--muted); }
[aria-expanded=true] b { transform:rotate(90deg); }
.date-group { display:grid; grid-template-columns:clamp(36px,4vw,56px) minmax(0,1fr); align-items:start; }
.date-group + .date-group { border-top:1px solid var(--line); }
time { padding:9px 0 0; font:500 clamp(21px,1.9vw,26px)/1.2 var(--font-numeral); color:var(--muted); }
.catalog-line { display:flex; align-items:center; gap:var(--row-gap); }
.catalog-line a { color:var(--ink); display:flex; min-width:0; align-items:center; gap:7px; flex:1; min-height:41px; padding:5px 7px; border-radius:7px; }
a:is(:hover,:focus-visible,[aria-current]) { background:color-mix(in srgb,var(--accent-soft) 45%,transparent); color:var(--accent-deep); }
.entry-title { min-width:0; font:500 clamp(16px,1.4vw,19px)/1.55 var(--font-serif); overflow-wrap:anywhere; }
.picture { width:16px; height:16px; flex:none; stroke:currentColor; fill:none; stroke-width:1.5; color:var(--muted); }
.fold { width:10px; height:10px; flex:none; background:linear-gradient(45deg,var(--warm) 50%,transparent 51%); }
.leader { flex:1 1 56px; min-width:0; display:flex; justify-content:flex-end; }
.leader.shown::after { content:''; width:min(100%, 16ch); border-bottom:1px dotted var(--line-strong); transform:translateY(4px); }
.folio { flex:none; min-width:5.8ch; text-align:right; font:500 17px/1.3 var(--font-numeral); color:var(--accent-deep); white-space:nowrap; }
.folio small { margin-inline-start:3px; font:var(--type-meta); color:var(--muted); }
@media(pointer:coarse) {
  .book-index { --row-action-size: 44px; }
  h2 button, h3 button, .index-status, .catalog-line a { min-height:44px; }
}
@media(max-width:540px) {
  .book-index { --row-gap: 3px; padding-inline:0; }
  .date-group { grid-template-columns:29px minmax(0,1fr); }
  .catalog-line a { gap:4px; padding-inline:2px; }
  .index-heading { margin-inline-end:calc(var(--row-action-size) + var(--row-gap) + 2px); }
  .leader { flex-basis:0; }
  .leader.shown::after { display:none; }
  .folio { font-size:15px; min-width:4.8ch; }
}
</style>
