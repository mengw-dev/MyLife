<script setup lang="ts">
import { computed, ref, watch } from 'vue'
import DayContents from '@/modules/yearbook/components/DayContents.vue'
import RecordActions from '@/shared/components/RecordActions.vue'
import RecordKind from '@/shared/components/RecordKind.vue'
import { ENTRY_LABELS } from '@/shared/types/entry'
import { useBookmarks } from '@/modules/yearbook/reading'
import { catalogChapters, groupCatalog, bookPage } from './catalog'
import { itemKey, type LibraryItem } from './library'

const props = defineProps<{
  rows: LibraryItem[]
  dates: string[]
  activeDate: string
  current?: string
  busy: boolean
  pageOf: (date: string) => number
  indexLoading: boolean
  indexError: boolean
}>()
const emit = defineEmits<{ edit: [row: LibraryItem]; remove: [row: LibraryItem]; locate: [date: string]; select: [row: LibraryItem]; retryIndex: [] }>()
const openYear = ref('')
watch(() => props.activeDate, date => { openYear.value = date.slice(0, 4) }, { immediate: true })
function toggleYear(year: string, latest: string) {
  openYear.value = openYear.value === year ? '' : year
  if (openYear.value && !props.activeDate.startsWith(year)) emit('locate', latest)
}
const expanded = ref(new Set<string>())
watch([() => props.current, () => props.rows], ([key, rows]) => {
  const row = rows.find(row => itemKey(row) === key)
  if (row && rows.find(entry => entry.date === row.date) !== row) expanded.value.add(row.date)
}, { immediate: true })
const chapters = computed(() => catalogChapters(props.dates))
const years = computed(() => groupCatalog(props.rows))
const { data, error, retry } = useBookmarks()
const folded = computed(() => new Set(data.value?.map(itemKey)))
</script>

<template>
  <div class="contents">
    <nav v-if="chapters.size" class="chapters" aria-label="按年份和月份翻阅">
      <section v-for="[year, chapter] in chapters" :key="year">
        <button type="button" class="chapter" :aria-current="activeDate.startsWith(year) || undefined"
          :aria-expanded="openYear === year" @click="toggleYear(year, chapter.latest)">
          <span>{{ year }}</span><small>{{ chapter.days }} 天</small>
        </button>
        <div v-if="openYear === year" class="months">
          <button v-for="[month, date] in chapter.months" :key="month" type="button"
            :aria-current="activeDate.startsWith(month) || undefined"
            :aria-label="year + ' 年 ' + Number(month.slice(5)) + ' 月'" @click="$emit('locate', date)">
            {{ Number(month.slice(5)) }}月
          </button>
        </div>
      </section>
    </nav>
    <div class="book-index">
      <div class="index-heading">
        <button v-if="error" type="button" class="index-status" @click="retry">重试读取折页</button>
        <span v-else>日期与篇目</span>
        <button v-if="indexError" type="button" class="index-status" title="书页编号读取失败" @click="$emit('retryIndex')">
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
                      <DayContents v-if="!index" :date="date" :rows="records" :expanded="expanded.has(date)"
                        @toggle="expanded.has(date) ? expanded.delete(date) : expanded.add(date)" />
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
h2 { display:flex; align-items:center; margin:0; }
h2::after { content:''; height:1px; margin-left:18px; flex:1; background:var(--line); }
button { color:inherit; border:none; background:none; padding:4px 0; cursor:pointer; display:flex; align-items:center; gap:8px; }
h2 { font:600 20px/1.5 var(--font-serif); color:var(--warm); padding-block:8px; }
.contents { display:flex; align-items:start; gap:clamp(16px,3vw,44px); padding:10px 6px 0; }
.book-index { flex:1; min-width:0; }
.chapters {
  flex:none; width:clamp(154px,17vw,206px);
  padding-right:clamp(12px,2vw,26px); border-right:1px solid var(--line);
}
.chapter { width:100%; min-height:44px; justify-content:space-between; color:var(--ink-2); }
.chapter span { font:500 22px/1.4 var(--font-numeral); }
.chapter::after { content:''; width:6px; height:6px; border:solid var(--muted); border-width:0 1px 1px 0; transform:rotate(-45deg); }
.chapter[aria-expanded=true]::after { transform:rotate(45deg); }
.chapter small { margin-left:auto; font:var(--type-meta); color:var(--muted); }
.months { display:grid; grid-template-columns:repeat(3,1fr); padding-bottom:10px; gap:3px; }
.months button { justify-content:center; min-height:32px; border-radius:8px; font:var(--type-meta); }
.chapter[aria-current] { color:var(--warm); }
.months button[aria-current] {
  color:var(--accent-deep);
  background:color-mix(in srgb,var(--accent) 13%,transparent);
  box-shadow:inset 0 0 0 1px color-mix(in srgb,var(--accent) 28%,transparent);
}
@media(min-width:721px) {
  .chapters {
    position:sticky; top:10px; max-height:calc(100cqh - 10px); overflow-y:auto;
    overscroll-behavior:contain; scrollbar-width:thin; scrollbar-color:var(--library-scroll-thumb, var(--line)) transparent;
  }
}
@media(max-width:720px) {
  .contents { display:block; padding:0; }
  .chapters { display:flex; width:100%; gap:14px; position:static; padding:0; border:0; }
  .chapter span { font-size:17px; }
  .chapter small { display:none; }
  .chapters { flex-wrap:wrap; gap:0 12px; }
  .chapters section { display:contents; }
  .chapter { width:auto; }
  .months { order:1; width:100%; display:flex; flex-wrap:wrap; padding-bottom:0; gap:2px; }
  .months button { min-width:40px; flex:1; }
}
.date-group { display:grid; grid-template-columns:clamp(36px,4vw,56px) minmax(0,1fr); align-items:start; }
.date-group + .date-group { border-top:1px solid var(--line); }
time { padding:9px 0 0; font:500 clamp(21px,1.9vw,26px)/1.2 var(--font-numeral); color:var(--muted); }
.catalog-line { position:relative; min-height:44px; display:flex; align-items:center; gap:var(--row-gap); }
.catalog-line a { color:var(--ink); display:flex; min-width:0; align-items:center; gap:7px; flex:1; min-height:41px; padding:5px 7px; border-radius:7px; }
@media (hover:hover) {
  .chapter:hover { color:var(--warm); }
  .months button:not([aria-current]):hover, .catalog-line a:hover {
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
  .months button, .index-status, .catalog-line a { min-height:44px; }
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
