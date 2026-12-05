<script setup lang="ts">
import { computed, ref } from 'vue'
import { ElMessageBox } from 'element-plus'
import ResourceState from '@/shared/components/ResourceState.vue'
import { useResource } from '@/shared/composables/useResource'
import { useUnsavedGuard } from '@/shared/composables/useUnsavedGuard'
import { todayKey, validDateKey } from '@/shared/utils/date'
import { useAuthStore } from '@/stores/auth'
import MonthReviewEditor from '../components/MonthReviewEditor.vue'
import ReviewNavigation from '../components/ReviewNavigation.vue'
import { fetchMonthProfile } from '../api/timeline.api'
import { useTimelineStore } from '../stores/timeline'
import type { MonthProfile } from '../types/timeline'

const auth = useAuthStore()
const timeline = useTimelineStore()
const selected = ref(todayKey().slice(0, 7))
const requested = ref(selected.value)
const validPeriod = computed(() => validDateKey(requested.value + '-01'))
const notice = ref('')
const editor = ref<InstanceType<typeof MonthReviewEditor>>()
const { data, error, loading, retry } = useResource(() => {
  void auth.generation
  const [year, month] = selected.value.split('-').map(Number)
  return fetchMonthProfile(year, month)
})
useUnsavedGuard(() => !!(editor.value?.dirty || editor.value?.busy))

async function chooseMonth() {
  if (!validPeriod.value || requested.value === selected.value || editor.value?.busy) return
  if (editor.value?.dirty) {
    try {
      await ElMessageBox.confirm('切换月份会放弃尚未保存的修改。', '切换月份', {
        confirmButtonText: '放弃并切换', cancelButtonText: '继续编辑',
      })
    } catch { return }
  }
  selected.value = requested.value
  notice.value = ''
}

function onSaved(profile: MonthProfile) {
  data.value = profile
  notice.value = '月度回顾已保存。'
  timeline.invalidateTimelineData()
}
</script>

<template>
  <section class="monthly-page scroll-page">
    <header class="workspace-heading">
      <h1>月度回顾</h1>
      <RouterLink class="timeline-link" :to="'/timeline/year/' + Number(selected.slice(0, 4)) + '/month/' + Number(selected.slice(5))">
        在时间线上查看 →
      </RouterLink>
    </header>
    <ReviewNavigation active="month" />
    <div class="workspace-panel monthly-panel">
      <form class="month-selection" @submit.prevent="chooseMonth">
        <label>选择年月
          <input v-model="requested" type="month" min="1000-01" max="9999-12" :disabled="editor?.busy" required>
        </label>
        <button type="submit" class="quiet-button" :disabled="!validPeriod || requested === selected || editor?.busy">打开月份</button>
      </form>
      <ResourceState :loading="loading" :error="error" label="正在读取月度回顾…" @retry="retry">
        <p class="selected-period">{{ Number(selected.slice(0, 4)) }} 年 {{ Number(selected.slice(5)) }} 月</p>
        <MonthReviewEditor v-if="data" :key="selected" ref="editor" :profile="data" @saved="onSaved">
          <template #status><span role="status">{{ notice }}</span></template>
        </MonthReviewEditor>
      </ResourceState>
    </div>
  </section>
</template>

<style scoped>
.monthly-page { max-width: 740px; margin-inline: auto; }
.monthly-panel { padding: clamp(18px, 3vw, 32px); }
.timeline-link, .selected-period { color: var(--accent-deep); font: var(--type-meta); }
.timeline-link { display: inline-flex; align-items: center; min-height: 24px; }
.timeline-link:hover { text-decoration: underline; }
.month-selection { display: flex; align-items: end; flex-wrap: wrap; gap: 8px; margin-bottom: 14px; }
.month-selection label { display: grid; gap: 7px; font: var(--type-meta); }
.month-selection input { min-height: 38px; padding: 6px 9px; border: 1px solid var(--line-strong); border-radius: 8px; background: var(--surface); color: var(--ink); font: inherit; }
.selected-period { margin: 0 0 14px; }
</style>
