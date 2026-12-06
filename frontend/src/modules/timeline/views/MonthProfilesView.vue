<script setup lang="ts">
import { computed, ref } from 'vue'
import { ElMessageBox } from 'element-plus'
import ResourceState from '@/shared/components/ResourceState.vue'
import AppEmpty from '@/shared/components/AppEmpty.vue'
import { useResource } from '@/shared/composables/useResource'
import { useUnsavedGuard } from '@/shared/composables/useUnsavedGuard'
import { todayKey } from '@/shared/utils/date'
import { mediaThumbnailUrl } from '@/shared/utils/media'
import { useAuthStore } from '@/stores/auth'
import MonthReviewEditor from '../components/MonthReviewEditor.vue'
import ReviewNavigation from '../components/ReviewNavigation.vue'
import { fetchMonthProfile } from '../api/timeline.api'
import { useTimelineStore } from '../stores/timeline'
import type { MonthProfile } from '../types/timeline'

const auth = useAuthStore()
const timeline = useTimelineStore()
const selected = ref(todayKey().slice(0, 7))
const editing = ref(false)
const notice = ref('')
const editor = ref<InstanceType<typeof MonthReviewEditor>>()
const { data, error, loading, retry } = useResource(() => {
  void auth.generation
  const [year, month] = selected.value.split('-').map(Number)
  return fetchMonthProfile(year, month)
})
useUnsavedGuard(() => !!(editing.value && (editor.value?.dirty || editor.value?.busy)))

const year = computed(() => Number(selected.value.slice(0, 4)))
const month = computed(() => Number(selected.value.slice(5)))
const hasReview = computed(() => !!(data.value?.title || data.value?.summary))
const coverUrl = computed(() => data.value?.coverMediaId ? mediaThumbnailUrl(data.value.coverMediaId, 'medium') : '')

async function confirmLeaveEditing() {
  if (!editing.value || !editor.value?.dirty) return true
  try {
    await ElMessageBox.confirm('切换月份会放弃尚未保存的修改。', '切换月份', {
      confirmButtonText: '放弃并切换', cancelButtonText: '继续编辑',
    })
    return true
  } catch { return false }
}

async function switchTo(period: string) {
  if (period === selected.value || editor.value?.busy) return
  if (!await confirmLeaveEditing()) return
  selected.value = period
  editing.value = false
  notice.value = ''
}

function shiftMonth(delta: number) {
  const date = new Date(Date.UTC(year.value, month.value - 1 + delta, 1))
  const nextYear = date.getUTCFullYear()
  if (nextYear < 1000 || nextYear > 9999) return
  void switchTo(`${nextYear}-${String(date.getUTCMonth() + 1).padStart(2, '0')}`)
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
      <h1>月度回顾</h1>
      <RouterLink class="timeline-link" :to="'/timeline/year/' + year + '/month/' + month">
        在时间线上查看 →
      </RouterLink>
    </header>
    <ReviewNavigation active="month" />
    <div class="month-switcher">
      <button type="button" class="quiet-button" :disabled="editor?.busy" @click="shiftMonth(-1)">‹ 上月</button>
      <div class="month-chips" role="group" aria-label="选择月份">
        <button v-for="m in 12" :key="m" type="button" :class="{ active: m === month }"
          :aria-pressed="m === month" :disabled="editor?.busy"
          @click="switchTo(`${year}-${String(m).padStart(2, '0')}`)">{{ m }} 月</button>
      </div>
      <button type="button" class="quiet-button" :disabled="editor?.busy" @click="shiftMonth(1)">下月 ›</button>
    </div>
    <div class="workspace-panel monthly-panel scroll-content">
      <ResourceState :loading="loading" :error="error" label="正在读取月度回顾…" @retry="retry">
        <template v-if="data">
          <article v-if="!editing" class="review-spread">
            <div v-if="coverUrl" class="review-cover"><img :src="coverUrl" :alt="`${year} 年 ${month} 月封面`"></div>
            <div class="review-body">
              <p class="review-kicker">MONTHLY REVIEW</p>
              <h2 class="review-period">{{ year }} 年 {{ month }} 月</h2>
              <h3 v-if="data.title" class="review-title">{{ data.title }}</h3>
              <p v-if="data.summary" class="review-summary">{{ data.summary }}</p>
              <AppEmpty v-if="!hasReview" text="这个月还没有写下回顾" />
              <div class="review-actions">
                <button v-if="!hasReview" type="button" class="primary-link" @click="editing = true">写下本月回顾</button>
                <button v-else type="button" class="quiet-button" @click="editing = true">编辑回顾</button>
                <span v-if="notice" role="status" class="review-notice">{{ notice }}</span>
              </div>
            </div>
          </article>
          <MonthReviewEditor v-else :key="selected" ref="editor" :profile="data" cancellable
            @saved="onSaved" @cancel="editing = false">
            <template #status><span role="status">{{ notice }}</span></template>
          </MonthReviewEditor>
        </template>
      </ResourceState>
    </div>
  </section>
</template>

<style scoped>
.monthly-page { max-width: 860px; margin-inline: auto; }
.monthly-panel { padding: clamp(18px, 3vw, 32px); }
.timeline-link { display: inline-flex; align-items: center; min-height: 24px; color: var(--accent-deep); font: var(--type-meta); }
.timeline-link:hover { text-decoration: underline; }
.month-switcher { display: flex; align-items: center; justify-content: center; gap: 12px; flex-wrap: wrap; margin-bottom: 14px; }
.month-chips { display: flex; flex-wrap: wrap; justify-content: center; gap: 4px; flex: 0 1 auto; min-width: 0; }
.month-chips button {
  min-height: 32px; padding: 4px 10px; border: 1px solid transparent; border-radius: 999px;
  background: transparent; color: var(--muted); font: 550 12px/1.4 var(--font-sans); cursor: pointer;
}
.month-chips button:hover { background: var(--bg-soft); color: var(--ink); }
.month-chips button.active { background: var(--accent-soft); color: var(--accent-deep); border-color: var(--line); font-weight: 600; }
.review-spread { display: grid; grid-template-columns: minmax(0, 220px) minmax(0, 1fr); gap: clamp(16px, 2.6vw, 28px); align-items: start; }
.review-spread:not(:has(.review-cover)) { grid-template-columns: minmax(0, 1fr); }
.review-cover img { width: 100%; aspect-ratio: 4 / 3; object-fit: cover; border-radius: 14px; border: 1px solid var(--line); }
.review-body { min-width: 0; }
.review-kicker { margin: 0 0 6px; color: var(--warm); font: 600 9px/1.5 var(--font-sans); letter-spacing: .17em; }
.review-period { margin: 0 0 10px; color: var(--ink); font: 600 clamp(28px, 3vw, 40px)/1.25 var(--font-serif); letter-spacing: -.04em; }
.review-title { margin: 0 0 10px; color: var(--ink); font: 600 21px/1.5 var(--font-serif); }
.review-summary { margin: 0; max-width: 40em; color: var(--ink-2); font: 400 var(--reading-font-size)/1.9 var(--font-sans); white-space: pre-wrap; overflow-wrap: anywhere; }
.review-actions { display: flex; align-items: center; gap: 10px; flex-wrap: wrap; margin-top: 18px; }
.review-notice { color: var(--accent-deep); font: var(--type-meta); }
@media (max-width: 640px) {
  .review-spread { grid-template-columns: minmax(0, 1fr); }
  .review-cover img { aspect-ratio: 16 / 9; }
}
</style>
