<script setup lang="ts">
import { computed, ref, watch } from 'vue'
import { ElMessageBox, ElSelect, ElOption } from 'element-plus'
import ResourceState from '@/shared/components/ResourceState.vue'
import CollectionEmpty from '@/shared/components/CollectionEmpty.vue'
import { useResource } from '@/shared/composables/useResource'
import { useUnsavedGuard } from '@/shared/composables/useUnsavedGuard'
import { useReviewPeriod } from '../composables/useReviewPeriod'
import { mediaThumbnailUrl } from '@/shared/utils/media'
import { useAuthStore } from '@/stores/auth'
import MonthReviewEditor from '../components/review/MonthReviewEditor.vue'
import ReviewNavigation from '../components/review/ReviewNavigation.vue'
import { fetchMonthProfile } from '../api/timeline.api'
import { useTimelineStore } from '../stores/timeline'
import type { MonthProfile } from '../types/timeline'

const auth = useAuthStore()
const timeline = useTimelineStore()
const { selected, year, month, query, selectPeriod } = useReviewPeriod('month', confirmLeaveEditing)
const yearSearch = ref('')
const optionYear = computed(() => /^[1-9]\d{3}$/.test(yearSearch.value) ? Number(yearSearch.value) : year.value)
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

const hasReview = computed(() => !!(data.value?.title || data.value?.summary || data.value?.coverMediaId))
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
        查看年鉴 ↗
      </RouterLink>
    </header>
    <div class="period-switcher">
      <button type="button" aria-label="上月" :disabled="editor?.busy" @click="shiftMonth(-1)">
        <svg viewBox="0 0 24 24" aria-hidden="true"><path d="M14 6l-6 6 6 6"/></svg>
      </button>
      <ElSelect aria-label="选择月份或输入四位年份" filterable :model-value="selected" :disabled="editor?.busy"
        :filter-method="(term: string) => yearSearch = term.trim()" @visible-change="yearSearch = ''" @change="selectPeriod">
        <template #header>输入四位年份可跨年选择</template>
        <ElOption v-for="m in 12" :key="optionYear + '-' + m" :value="optionYear + '-' + String(m).padStart(2, '0')"
          :label="optionYear + ' 年 ' + m + ' 月'" />
      </ElSelect>
      <button type="button" aria-label="下月" :disabled="editor?.busy" @click="shiftMonth(1)">
        <svg viewBox="0 0 24 24" aria-hidden="true"><path d="M10 6l6 6-6 6"/></svg>
      </button>
    </div>
    <div class="workspace-panel monthly-panel book-paper scroll-content">
      <ResourceState :loading="loading" :error="error" label="正在读取月度回顾…" @retry="retry">
        <template v-if="data">
          <article v-if="!editing" :key="year * 100 + month" class="review-spread">
            <div v-if="coverUrl" class="review-cover"><img :src="coverUrl" :alt="`${year} 年 ${month} 月封面`"></div>
            <div class="review-body" :class="{ 'is-empty': !hasReview }">
              <p class="review-kicker">月度回顾</p>
              <h2 v-if="!hasReview" class="review-period">{{ year }} 年 {{ month }} 月</h2>
              <h3 v-if="data.title" class="review-title">{{ data.title }}</h3>
              <p v-if="data.summary" class="review-summary">{{ data.summary }}</p>
              <CollectionEmpty v-if="!hasReview" compact title="这个月还没有写下回顾" />
              <div class="review-actions">
          <button v-if="!hasReview" type="button" class="primary-link" @click="notice = ''; editing = true">写下本月回顾</button>
          <button v-else type="button" class="quiet-button" @click="notice = ''; editing = true">编辑回顾</button>
                <span v-if="notice" role="status" class="review-notice">{{ notice }}</span>
              </div>
            </div>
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
.review-spread:not(:has(.review-cover)) { grid-template-columns: minmax(0, 1fr); }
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
</style>
