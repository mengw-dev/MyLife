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
}>()
defineEmits<{ edit: [row: LibraryItem]; remove: [row: LibraryItem]; toggle: [period: string]; select: [row: LibraryItem] }>()
const years = computed(() => groupCatalog(props.rows))
const { data, error, retry } = useBookmarks()
const folded = computed(() => new Set(data.value?.map(itemKey)))
</script>

<template>
  <div class="book-index">
    <button v-if="error" class="quiet-button" @click="retry">重新读取折页</button>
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
                <div v-for="row in records" :key="itemKey(row)" class="catalog-line">
                  <RouterLink :to="bookPage(row, date, $route.fullPath, true)" :data-key="itemKey(row)"
                    :aria-current="current === itemKey(row) ? 'true' : undefined" @click="$emit('select', row)">
                    <RecordKind :type="row.type" icon-only />
                    <span class="entry-title">{{ row.title || ENTRY_LABELS[row.type] }}</span>
                    <svg v-if="row.coverMediaId || row.illustrationId" class="picture" viewBox="0 0 20 20" role="img" aria-label="有照片">
                      <rect x="2" y="3" width="16" height="14" rx="2"/>
                      <path d="M3 15l5-5 3 3 2-2 4 4"/><circle cx="13" cy="7" r="1.2"/>
                    </svg>
                    <i v-if="folded.has(itemKey(row))" class="fold" role="img" aria-label="已折页"></i>
                    <span class="leader"></span>
                    <span class="folio" :aria-label="pageOf(date) ? '第 ' + pageOf(date) + ' 页' : '查看书页'">
                      {{ pageOf(date) || '↗' }}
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
.book-index { padding:0 clamp(6px,5vw,90px) 24px; }
.year + .year { margin-top:18px; }
h2, h3 { display:flex; align-items:center; margin:0; }
h2::after { content:''; height:1px; margin-left:18px; flex:1; background:var(--line); }
button { color:inherit; border:none; background:none; padding:4px 0; cursor:pointer; display:flex; align-items:center; gap:8px; }
h2 button { font:600 clamp(30px,3.2vw,44px)/1.3 var(--font-serif); letter-spacing:.03em; }
h2 span { font-size:17px; }
h3 button { min-height:42px; color:var(--warm); font:600 18px/1.4 var(--font-serif); }
button b { font:20px/1 var(--font-sans); color:var(--muted); }
[aria-expanded=true] b { transform:rotate(90deg); }
.date-group { display:grid; grid-template-columns:clamp(42px,5vw,74px) minmax(0,1fr); align-items:start; }
.date-group + .date-group { margin-top:5px; }
time { padding:5px 0; font:500 clamp(23px,2.2vw,30px)/1.2 var(--font-numeral); color:var(--muted); }
.catalog-line { display:flex; align-items:center; gap:6px; }
.catalog-line a { color:var(--ink); display:flex; min-width:0; align-items:center; gap:8px; flex:1; min-height:44px; padding:6px; border-radius:8px; }
a:is(:hover,:focus-visible,[aria-current]) { background:color-mix(in srgb,var(--accent-soft) 45%,transparent); color:var(--accent-deep); }
.entry-title { min-width:0; font:500 clamp(16px,1.4vw,19px)/1.55 var(--font-serif); overflow-wrap:anywhere; }
.picture { width:16px; height:16px; flex:none; stroke:currentColor; fill:none; stroke-width:1.5; color:var(--muted); }
.fold { width:10px; height:10px; flex:none; background:linear-gradient(45deg,var(--warm) 50%,transparent 51%); }
.leader { flex:1 10 64px; min-width:6px; border-bottom:1px dotted var(--line-strong); transform:translateY(4px); }
.folio { flex:none; min-width:2ch; text-align:right; font:500 18px/1.3 var(--font-numeral); color:var(--accent-deep); }
@media(pointer:coarse) { h3 button { min-height:44px; } }
@media(max-width:540px) {
  .book-index { padding-inline:0; }
  .date-group { grid-template-columns:32px minmax(0,1fr); }
  .catalog-line, .catalog-line a { gap:4px; }
  .catalog-line a { padding-inline:2px; }
  .leader { flex-basis:0; }
  .folio { font-size:16px; min-width:0; }
}
</style>
