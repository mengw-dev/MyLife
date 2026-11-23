<script setup lang="ts">
import { computed, nextTick, onBeforeUnmount, ref, watch } from 'vue'
import { onBeforeRouteLeave, useRouter } from 'vue-router'
import { useAuthStore } from '@/stores/auth'
import { todayKey, validDateKey } from '@/shared/utils/date'
import ResourceState from '@/shared/components/ResourceState.vue'
import TimelineFilter from '../components/TimelineFilter.vue'
import TimelineYearCard from '../components/TimelineYearCard.vue'
import { useTimeline } from '../composables/useTimeline'

const router = useRouter()
const auth = useAuthStore()
const timeline = useTimeline()
const { data, error, loading, retry } = timeline.load(timeline.years)
const key = 'mylife.overview.' + (timeline.demo.value ? 'demo' : auth.user?.id ?? 'guest')
const descending = ref(false)
const jumpDate = ref('')
let savedPosition = 0
try {
  descending.value = localStorage.getItem('mylife.year-order') === 'desc'
  savedPosition = Number(sessionStorage.getItem(key)) || 0
} catch { /* Browsing remains available without storage. */ }

const years = computed(() => descending.value ? [...(data.value ?? [])].reverse() : (data.value ?? []))
const activeYear = ref<number>()
let observer: IntersectionObserver | undefined

watch(data, async (value) => {
  observer?.disconnect()
  if (!value?.length) return
  await nextTick()
  if (savedPosition) {
    window.scrollTo({ top: savedPosition, behavior: 'instant' })
    savedPosition = 0
  }
  activeYear.value = years.value[0]?.year
  observer = new IntersectionObserver((entries) => {
    const first = entries.find(entry => entry.isIntersecting)
    if (first) activeYear.value = Number(first.target.id.slice(8))
  }, { rootMargin: '-80px 0px -55% 0px' })
  for (const year of years.value) {
    const node = document.getElementById('chapter-' + year.year)
    if (node) observer.observe(node)
  }
})

onBeforeRouteLeave(() => {
  try { sessionStorage.setItem(key, String(window.scrollY)) } catch { /* Optional preference. */ }
})
onBeforeUnmount(() => observer?.disconnect())

function toggleYearOrder() {
  descending.value = !descending.value
  try { localStorage.setItem('mylife.year-order', descending.value ? 'desc' : 'asc') } catch { /* Optional preference. */ }
}

function scrollToYear(year: number) {
  activeYear.value = year
  document.getElementById('chapter-' + year)?.scrollIntoView({ block: 'start', behavior: 'instant' })
}
</script>

<template>
  <div class="app-page overview">
    <section class="yearbook-hero" aria-labelledby="yearbook-title">
      <div>
        <p class="folio-kicker">{{ timeline.demo.value ? '公开年鉴 · 只读' : 'MYLIFE / 我的私人年鉴' }}</p>
        <h1 id="yearbook-title">把人生留住，<br class="mobile-break">慢慢翻阅。</h1>
        <p class="intro">{{ timeline.demo.value ? '翻开这份虚构年鉴，看看日常、学习和重要时刻如何在时间里相遇。' : '从一段经历、一张照片或一个想法开始，回到值得重读的日子。' }}</p>
      </div>
      <div class="folio-mark" aria-hidden="true">
        <svg viewBox="0 0 150 96" fill="none" stroke="currentColor">
          <path d="M75 25C56 11 31 11 8 17v59c23-7 48-7 67 8 19-15 44-15 67-8V17c-23-6-48-6-67 8Zm0 0v59M20 29c16-4 34-2 45 5M20 42c16-4 34-2 45 5M20 55c16-4 34-2 45 5m20-26c11-7 29-9 45-5m-45 18c11-7 29-9 45-5m-45 18c11-7 29-9 45-5" stroke-width="1.4"/>
          <path d="M25 3h100M25 92h100" stroke-width=".7" opacity=".5"/>
        </svg>
        <span>THE YEARS WE KEEP</span>
      </div>
    </section>

    <div class="chapter-toolbar">
      <div class="toolbar-heading"><span aria-hidden="true">✦</span><h2>人生时间线</h2></div>
      <TimelineFilter :types="timeline.types.value" @change="timeline.filter" />
    </div>

    <ResourceState :loading="loading" :error="error" label="正在打开年鉴…" @retry="retry">
      <div v-if="years.length" class="yearbook-grid">
        <aside class="year-index">
          <p>年份索引</p>
          <nav aria-label="年份索引">
            <button v-for="year in years" :key="year.year" type="button"
              :aria-current="activeYear === year.year ? 'location' : undefined"
              @click="scrollToYear(year.year)">{{ year.year }}</button>
          </nav>
        </aside>
        <div class="chapter-list">
          <div class="chapter-actions">
            <label class="year-picker"><span>定位年份</span>
              <select :value="activeYear" @change="scrollToYear(Number(($event.target as HTMLSelectElement).value))">
                <option v-for="year in years" :key="year.year" :value="year.year">{{ year.year }} 年</option>
              </select>
            </label>
            <button type="button" class="quiet-button" @click="scrollToYear(Math.max(...years.map(y => y.year)))">最近年份</button>
            <button type="button" class="quiet-button" @click="toggleYearOrder">{{ descending ? '从早到晚' : '从近到远' }}</button>
            <button v-if="!timeline.demo.value" type="button" class="quiet-button" @click="router.push(timeline.dayLink(todayKey()))">今天</button>
            <details class="date-jump">
              <summary class="quiet-button">指定日期</summary>
              <form @submit.prevent="validDateKey(jumpDate) && router.push(timeline.dayLink(jumpDate))">
                <input v-model="jumpDate" type="date" aria-label="要查找的日期" min="1000-01-01" max="9999-12-31" required>
                <button type="submit" class="quiet-button" :disabled="!validDateKey(jumpDate)">打开</button>
              </form>
            </details>
          </div>
          <TimelineYearCard v-for="(year, index) in years" :key="year.year" :year="year" :index="index"
            :to="timeline.yearLink(year.year)" :cover="year.coverMediaId ? timeline.cover(year.coverMediaId) : null" />
        </div>
      </div>
      <section v-else class="yearbook-empty">
        <p class="folio-kicker">{{ timeline.types.value ? '当前筛选' : '扉页' }}</p>
        <h2>{{ timeline.types.value ? '没有匹配的记录' : '从一段记得的时光开始' }}</h2>
        <p>{{ timeline.types.value ? '可以切换到全部，看看其他经历。' : '不必从今天开始。补写过去的一天，也能成为年鉴的第一页。' }}</p>
        <div class="empty-actions">
          <button v-if="timeline.types.value" class="quiet-button" @click="timeline.filter()">查看全部</button>
          <RouterLink v-else-if="!timeline.demo.value" class="primary-link" to="/manage/diaries/new">写下第一篇日记</RouterLink>
          <RouterLink v-if="!timeline.demo.value" class="quiet-button" to="/demo">看看公开年鉴</RouterLink>
        </div>
      </section>
    </ResourceState>
    <footer class="yearbook-footer">MYLIFE <span>·</span> {{ timeline.demo.value ? '人物与经历均为虚构' : '为值得记住的日子留一页' }}</footer>
  </div>
</template>

<style scoped>
.overview { max-width: 1200px; }
.yearbook-hero { display: flex; align-items: center; justify-content: space-between; gap: 22px; padding: clamp(30px, 5vw, 65px) clamp(16px, 5vw, 54px); margin: 8px 0 32px; border-bottom: 1px solid var(--line); background: linear-gradient(112deg, var(--accent-soft), var(--bg) 85%); border-radius: 15px 15px 0 0; }
h1 { font: 600 clamp(32px, 5.1vw, 64px)/1.2 var(--font-serif); margin: 11px 0 16px; letter-spacing: -.035em; }
.intro { color: var(--muted); max-width: 42em; line-height: 1.85; margin: 0; }
.folio-mark { color: var(--accent); display: grid; justify-items: center; gap: 7px; flex: 0 0 clamp(90px, 17vw, 170px); padding-inline: 6px; }
.folio-mark svg { width: 100%; }
.folio-mark span { font-size: 9px; letter-spacing: .13em; text-align: center; }
.mobile-break, .year-picker { display: none; }
.chapter-toolbar { display: flex; flex-wrap: wrap; align-items: center; justify-content: space-between; gap: 12px; margin-bottom: 18px; }
.toolbar-heading { display: flex; align-items: center; gap: 8px; color: var(--accent-deep); }
.toolbar-heading h2 { font: 600 23px/1.3 var(--font-serif); }
.yearbook-grid { display: grid; grid-template-columns: 82px minmax(0, 1fr); gap: 26px; }
.year-index { position: sticky; top: 86px; align-self: start; max-height: calc(100dvh - 106px); overflow: auto; }
.year-index p { font-size: 11px; color: var(--muted); letter-spacing: .12em; margin: 8px 0; }
.year-index nav { display: grid; gap: 5px; }
.year-index button { text-align: left; min-height: 38px; border: 1px solid transparent; border-radius: 6px; background: none; color: var(--ink-2); padding: 4px 8px; font: 17px var(--font-numeral); }
.year-index button[aria-current] { background: var(--accent-soft); color: var(--accent-deep); }
.chapter-actions { display: flex; align-items: center; flex-wrap: wrap; gap: 7px; justify-content: flex-end; margin-bottom: 18px; }
.date-jump { position: relative; }
.date-jump summary { cursor: pointer; }
.date-jump form { display: flex; gap: 6px; padding: 8px; position: absolute; z-index: 2; right: 0; top: calc(100% + 6px); border: 1px solid var(--line); border-radius: 8px; background: var(--surface); box-shadow: var(--shadow-panel); }
.date-jump input { min-width: 0; border: 1px solid var(--line-strong); border-radius: 6px; padding: 4px 5px; background: var(--bg); color: var(--ink); }
.yearbook-empty { text-align: center; padding: clamp(24px, 6vw, 64px); border: 1px solid var(--line); background: var(--surface); border-radius: var(--radius-card); }
.yearbook-empty h2 { font: 600 clamp(21px, 4vw, 30px) var(--font-serif); margin: 8px 0; }
.yearbook-empty p:not(.folio-kicker) { color: var(--muted); }
.empty-actions { display: flex; flex-wrap: wrap; gap: 8px; justify-content: center; margin-top: 18px; }
.yearbook-footer { text-align: center; padding: 25px 0 10px; color: var(--muted); font-size: 12px; letter-spacing: .07em; }
.yearbook-footer span { margin: 0 5px; }
@media (max-width: 680px) {
  .yearbook-grid { display: block; } .year-index { display: none; } .year-picker { display: inline-flex; align-items: center; gap: 5px; font-size: 12px; margin-right: auto; color: var(--muted); }
  .year-picker select { border: 1px solid var(--line-strong); border-radius: 7px; background: var(--surface); padding: 6px; color: var(--ink); }
  .yearbook-hero { margin-top: 0; margin-bottom: 23px; } .mobile-break { display: inline; }
}
@media (max-width: 420px) { .folio-mark { display: none; } .chapter-actions { justify-content: flex-start; } .date-jump form { position: static; flex-wrap: wrap; } }
</style>
