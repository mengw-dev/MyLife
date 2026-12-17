<script setup lang="ts">
import { computed, ref, watch } from 'vue'
import { ElMessageBox } from 'element-plus'
import ResourceState from '@/shared/components/ResourceState.vue'
import { useResource } from '@/shared/composables/useResource'
import { useUnsavedGuard } from '@/shared/composables/useUnsavedGuard'
import { useReviewPeriod } from '../composables/useReviewPeriod'
import { mediaThumbnailUrl } from '@/shared/utils/media'
import { useAuthStore } from '@/stores/auth'
import MonthReviewEditor from '../components/review/MonthReviewEditor.vue'
import ReviewNavigation from '../components/review/ReviewNavigation.vue'
import ReviewPeriodPicker from '../components/review/ReviewPeriodPicker.vue'
import ReviewCalendar from '../components/ReviewCalendar.vue'
import { useReadingModes } from '@/modules/yearbook/readingModes'
import { periodRecordSearch } from '../utils/reviewPeriod'
import { fetchMonthProfile } from '../api/timeline.api'
import { useTimelineStore } from '../stores/timeline'
import type { MonthProfile } from '../types/timeline'

const auth = useAuthStore()
const timeline = useTimelineStore()
const { selected, year, month, query, selectPeriod } = useReviewPeriod('month', confirmLeaveEditing)
const editing = ref(false)
const notice = ref('')
const editor = ref<InstanceType<typeof MonthReviewEditor>>()
const { data, error, loading, retry } = useResource(() => {
  void auth.generation
  return fetchMonthProfile(year.value, month.value)
})
const confirmDiscard = useUnsavedGuard(() => !!(editing.value && (editor.value?.dirty || editor.value?.busy)))

async function cancelEditing() {
  if (!editor.value?.busy && await confirmDiscard()) editing.value = false
}

const reading = useReadingModes()
const hasReview = computed(() => !!(data.value?.title || data.value?.summary || data.value?.coverMediaId))
const relatedRecords = computed(() => periodRecordSearch(year.value, month.value))
const coverUrl = computed(() => data.value?.coverMediaId ? mediaThumbnailUrl(data.value.coverMediaId, 'medium') : '')

async function confirmLeaveEditing() {
  if (editor.value?.busy) return false
  if (!editing.value || !editor.value?.dirty) return true
  try {
    await ElMessageBox.confirm('切换月份会放弃尚未保存的修改。', '切换月份', {
      confirmButtonText: '放弃并切换', cancelButtonText: '继续编辑',
    })
    return true
  } catch { return false }
}

watch(selected, () => {
  editing.value = false
  notice.value = ''
})

function shiftMonth(delta: number) {
  const date = new Date(Date.UTC(year.value, month.value - 1 + delta, 1))
  const nextYear = date.getUTCFullYear()
  if (nextYear < 1000 || nextYear > 9999) return
  selectPeriod(`${nextYear}-${String(date.getUTCMonth() + 1).padStart(2, '0')}`)
}

function onSaved(profile: MonthProfile) {
  data.value = profile
  notice.value = '月度回顾已保存。'
  editing.value = false
  timeline.invalidateTimelineData()
}
</script>

<template>
  <section class="monthly-page scroll-page">
    <header class="workspace-heading">
      <ReviewNavigation active="month" :query="query" />
      <RouterLink class="timeline-link" :to="'/timeline/year/' + year + '/month/' + month">
        查看长卷 ↗
      </RouterLink>
    </header>
    <ReviewPeriodPicker level="month" :year="year" :month="month" :disabled="editor?.busy" @step="shiftMonth" @select="selectPeriod" />
    <div class="workspace-panel monthly-panel book-paper scroll-content">
      <ResourceState :loading="loading" :error="error" label="正在读取月度回顾…" @retry="retry">
        <template v-if="data">
          <article v-if="!editing" :key="year * 100 + month" class="review-spread" :class="{ compact: !reading.modes.library }">
            <div v-if="coverUrl" class="review-cover"><img :src="coverUrl" :alt="`${year} 年 ${month} 月封面`"></div>
            <div class="review-body" :class="{ 'is-empty': !hasReview }">
              <p class="review-kicker">月度回顾</p>
              <h2 class="review-period">{{ year }} 年 {{ month }} 月</h2>
              <h3 v-if="data.title" class="review-title">{{ data.title }}</h3>
              <p v-if="data.summary" class="review-summary">{{ data.summary }}</p>
              <p v-if="!hasReview" class="review-summary">这个月，哪一天最想再读一遍？</p>
              <div class="review-actions">
          <button v-if="!hasReview" type="button" class="primary-link" @click="notice = ''; editing = true">写下本月回顾</button>
          <button v-else type="button" class="quiet-button" @click="notice = ''; editing = true">编辑回顾</button>
                <RouterLink class="quiet-button" :to="relatedRecords">翻看本月记录</RouterLink>
                <span v-if="notice" role="status" class="review-notice">{{ notice }}</span>
              </div>
            </div>
            <ReviewCalendar v-if="!hasReview" :year="year" :month="month" />
          </article>
          <MonthReviewEditor v-else :key="selected" ref="editor" :profile="data" cancellable
          @saved="onSaved" @cancel="cancelEditing">
            <template #status><span role="status">{{ notice }}</span></template>
          </MonthReviewEditor>
        </template>
      </ResourceState>
    </div>
  </section>
</template>

<style scoped>
.monthly-page { max-width: 1020px; margin-inline: auto; }
.monthly-panel { padding: clamp(18px, 3vw, 32px); }
.timeline-link { display: inline-flex; align-items: center; min-height: 24px; color: var(--accent-deep); font: var(--type-meta); }
.timeline-link:hover { text-decoration: underline; }
.review-spread { display: grid; grid-template-columns: minmax(0, 46%) minmax(0, 1fr); gap: clamp(16px, 2.6vw, 28px); align-items: center; }
.review-spread:not(:has(.review-cover,.calendar)) { grid-template-columns: minmax(0, 1fr); }
.review-cover img { width: 100%; aspect-ratio: 4 / 3; object-fit: cover; border-radius: 14px; border: 1px solid var(--line); }
.review-body { min-width: 0; }
.review-kicker { margin:0 0 12px; color:var(--warm); font:600 13px/1.5 var(--font-sans); letter-spacing:.1em; }
.review-period { margin: 0 0 10px; color: var(--ink); font: 600 clamp(28px, 3vw, 40px)/1.25 var(--font-serif); letter-spacing: -.04em; }
.review-title { margin:0 0 14px; font:600 clamp(24px,2.4vw,32px)/1.45 var(--font-serif); overflow-wrap:anywhere; }
.review-summary { margin: 0; max-width: 40em; color: var(--ink-2); font: 400 var(--reading-font-size)/1.9 var(--font-sans); white-space: pre-wrap; overflow-wrap: anywhere; }
.review-actions { display: flex; align-items: center; gap: 10px; flex-wrap: wrap; margin-top: 18px; }
.review-notice { color: var(--accent-deep); font: var(--type-meta); }
@media (max-width: 640px) {
  .review-spread { grid-template-columns: minmax(0, 1fr); }
  .review-cover img { aspect-ratio: 16 / 9; }
}
.review-body.is-empty { align-items:start; text-align:left; padding-block:clamp(8px,2vh,20px); }
.review-body.is-empty .review-actions { justify-content:start; }
.review-spread:has(.calendar) { padding:clamp(16px,3vw,44px); }
.review-spread.compact { background-image:none; box-shadow:none; }
.review-spread.compact .review-period { font:var(--type-subtitle); }
@media(min-width:761px) {
  .review-spread .calendar { border-inline-start:1px solid var(--line); padding-inline-start:clamp(14px,3vw,40px); }
}
@media(max-width:760px) {
  .review-spread:has(.calendar) { grid-template-columns:minmax(0,1fr); }
}
</style>
