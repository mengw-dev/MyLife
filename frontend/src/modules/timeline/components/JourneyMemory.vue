<script setup lang="ts">
import { computed, ref } from 'vue'
import { ElMessageBox } from 'element-plus'
import { useAuthStore } from '@/stores/auth'
import { useResource } from '@/shared/composables/useResource'
import AppImage from '@/shared/components/AppImage.vue'
import RecordKind from '@/shared/components/RecordKind.vue'
import MonthReviewEditor from './review/MonthReviewEditor.vue'
import { fetchMonthProfile } from '../api/timeline.api'
import { useTimelineStore } from '../stores/timeline'
import type { JourneyMemory } from '../types/journey'
import type { MonthProfile } from '../types/timeline'

const props = defineProps<{ memory: JourneyMemory }>()
defineEmits<{ open: []; read: []; retry: [] }>()

const timeline = useTimelineStore()
const auth = useAuthStore()
const editing = ref(false)
const editor = ref<InstanceType<typeof MonthReviewEditor>>()
const isEditing = computed(() => !!(editor.value?.dirty || editor.value?.busy))
const review = useResource(async () => {
  void auth.generation
  if (props.memory.level !== 'month') return undefined
  const [year, month] = props.memory.key.split('-').map(Number)
  return fetchMonthProfile(year, month)
})

async function confirmDiscard() {
  if (editor.value?.busy) return false
  if (!editor.value?.dirty) return true
  try {
    await ElMessageBox.confirm('放弃这次尚未保存的回顾修改？', '未保存的修改', {
      confirmButtonText: '放弃修改', cancelButtonText: '继续编辑',
    })
    return true
  } catch {
    return false
  }
}

async function cancelEditing() {
  if (await confirmDiscard()) editing.value = false
}

function onSaved(profile: MonthProfile) {
  review.data.value = profile
  editing.value = false
  timeline.invalidateTimelineData()
}

defineExpose({ isEditing, confirmDiscard })
</script>

<template>
  <section class="memory" :aria-busy="memory.status === 'loading'">
    <MonthReviewEditor v-if="editing && review.data.value" ref="editor" :profile="review.data.value"
      cancellable @saved="onSaved" @cancel="cancelEditing" />
    <template v-else>
      <div class="memory-body" :class="{ annual: memory.level === 'year' }">
        <div>
          <RecordKind v-if="memory.entry && memory.level !== 'month'" :type="memory.entry.type" />
          <h2>{{ memory.title }}</h2>
          <p v-if="review.data.value?.summary" class="review-body">{{ review.data.value.summary }}</p>
          <p v-if="memory.level === 'month' && review.error.value" role="alert" class="save-error">
            {{ review.error.value }} <button type="button" class="quiet-button" @click="review.retry">重试</button>
          </p>
          <template v-if="memory.level === 'month' && memory.entry">
            <div class="month-fragment">
              <span>本月片段</span>
              <RecordKind :type="memory.entry.type" />
            </div>
            <h3 v-if="memory.entry.title">{{ memory.entry.title }}</h3>
            <p v-if="memory.entry.snippet">{{ memory.entry.snippet }}</p>
          </template>
          <p v-else-if="memory.status === 'error' || (memory.source !== 'empty' && memory.level !== 'month')" :class="{ 'period-overview': memory.level === 'year' && memory.source === 'profile' }">{{ memory.summary }}</p>
        </div>
        <AppImage v-if="memory.cover" class="cover" :ratio="memory.level === 'year' ? '2.15 / 1' : '4 / 3'" :src="memory.cover" alt="回忆照片" />
      </div>
      <footer v-if="memory.status === 'ready'">
        <button type="button" class="primary-link" @click="$emit('open')">{{ memory.level === 'day' ? (memory.count ? '查看当天记录（' + memory.count + '）' : '打开这一天') : memory.level === 'year' ? '浏览这一年的月份' : '浏览这个月的日期' }}</button>
        <button v-if="memory.level === 'month' && review.data.value" type="button" class="quiet-button" @click="editing = true">
          {{ memory.source === 'profile' ? '编辑月度回顾' : '写月度回顾' }}
        </button>
        <button v-if="memory.entry" type="button" class="quiet-button" @click="$emit('read')">阅读这篇{{ memory.entry.type === 'diary' ? '日记' : memory.entry.type === 'study' ? '学习记录' : '事件记录' }}</button>
      </footer>
      <button v-else-if="memory.status === 'error'" class="quiet-button" @click="$emit('retry')">重新读取</button>
    </template>
  </section>
</template>

<style scoped>
.memory-body { display:grid; grid-template-columns:minmax(0,1fr) auto; align-items:start; gap:16px; padding:8px 0 20px; }
h2 { margin:6px 0 8px; font:500 23px/1.45 var(--font-serif); color:var(--ink); overflow-wrap:anywhere; }
p { color:var(--ink-2); font:15px/1.8 var(--font-sans); overflow-wrap:anywhere; max-height:32vh; overflow:auto; }
.review-body { white-space: pre-wrap; font: var(--type-reading); }
.period-overview { white-space: pre-wrap; font: var(--type-reading); }
.cover { width:clamp(72px,18vw,122px); }
.month-fragment { display:flex; align-items:center; flex-wrap:wrap; gap:8px; margin-top:16px; color:var(--muted); font-size:13px; }
h3 { margin:6px 0 0; color:var(--ink); font-size:15px; overflow-wrap:anywhere; }
.save-error { margin:0; color:var(--danger); }
footer { display:flex; flex-wrap:wrap; gap:8px; padding-top:16px; border-top:1px solid var(--line); }
.annual { grid-template-columns: minmax(0, 1fr); }
.annual .cover { grid-row: 1; width: 100%; }
.annual h2 { margin: 0 0 10px; }
.annual p { max-height: none; }
</style>
