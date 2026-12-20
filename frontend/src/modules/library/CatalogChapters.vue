<script setup lang="ts">
import { computed, ref, watch } from 'vue'
import { catalogChapters } from './catalog'

const props = defineProps<{ dates: string[]; activeDate: string }>()
defineEmits<{ locate: [date: string] }>()
const chapters = computed(() => catalogChapters(props.dates))
const openYear = ref('')
watch(() => props.activeDate, date => { openYear.value = date.slice(0, 4) }, { immediate: true })
function toggleYear(year: string) {
  openYear.value = openYear.value === year ? '' : year
}
</script>

<template>
  <nav v-if="chapters.size" class="chapters" aria-label="按年份和月份翻阅">
    <section v-for="[year, chapter] in chapters" :key="year">
      <button type="button" class="chapter" :aria-current="activeDate.startsWith(year) || undefined"
        :aria-expanded="openYear === year" @click="toggleYear(year)">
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
</template>

<style scoped>
.chapters { border-top:1px solid var(--line); margin-top:12px; }
.chapters section + section { border-top:1px solid var(--line); }
button { color:inherit; border:0; background:none; padding:4px 6px; display:flex; align-items:center; gap:8px; }
.chapter { width:100%; min-height:44px; justify-content:space-between; color:var(--ink-2); }
.chapter span { font:500 22px/1.4 var(--font-numeral); }
.chapter::after { content:''; width:6px; height:6px; border:solid var(--muted); border-width:0 1px 1px 0; transform:rotate(-45deg); }
.chapter[aria-expanded=true]::after { transform:rotate(45deg); }
.chapter small { margin-left:auto; font:var(--type-meta); color:var(--muted); }
.months { display:grid; grid-template-columns:repeat(auto-fit,minmax(42px,1fr)); padding-bottom:10px; gap:3px; }
.months button { justify-content:center; min-height:32px; border-radius:8px; font:var(--type-meta); }
.chapter[aria-current] { color:var(--warm); }
.months button[aria-current] {
  color:var(--accent-deep);
  background:color-mix(in srgb,var(--accent) 13%,transparent);
  box-shadow:inset 0 0 0 1px color-mix(in srgb,var(--accent) 28%,transparent);
}

@media(hover:hover) {
  .chapter:hover { color:var(--warm); }
  .months button:hover { background:var(--accent-soft); }
}
@media(pointer:coarse) { .months button { min-height:44px; } }
</style>
