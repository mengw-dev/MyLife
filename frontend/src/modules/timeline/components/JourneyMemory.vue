<script setup lang="ts">
import { nextTick, onBeforeUnmount, ref } from 'vue'
import { useAuthStore } from '@/stores/auth'
import { saveMonthProfile } from '../api/timeline.api'
import { useTimelineStore } from '../stores/timeline'
import AppImage from '@/shared/components/AppImage.vue'
import RecordKind from '@/shared/components/RecordKind.vue'
import type { JourneyMemory } from '../types/journey'
const props = defineProps<{ memory: JourneyMemory }>()
defineEmits<{ open: []; read: []; retry: [] }>()

const timeline = useTimelineStore()
const auth = useAuthStore()
const editing = ref(false)
const saving = ref(false)
const title = ref('')
const error = ref('')
const titleInput = ref<HTMLInputElement>()
let disposed = false
onBeforeUnmount(() => { disposed = true })

async function editTitle() {
  title.value = props.memory.monthTitle ?? ''
  error.value = ''
  editing.value = true
  await nextTick()
  titleInput.value?.focus()
}

async function saveTitle() {
  if (saving.value) return
  const [year, month] = props.memory.key.split('-').map(Number)
  const generation = auth.generation
  saving.value = true
  error.value = ''
  try {
    await saveMonthProfile(year, month, { title: title.value.trim() || null })
    if (generation === auth.generation) timeline.invalidateTimelineData()
  } catch (cause) {
    if (!disposed) error.value = cause instanceof Error ? cause.message : '月度标题保存失败，请重试。'
  } finally {
    saving.value = false
  }
}
</script>

<template>
  <section class="memory" :aria-busy="memory.status === 'loading'">
    <form v-if="editing" class="month-title-form" :aria-busy="saving" @submit.prevent="saveTitle">
      <label for="journey-month-title">月度标题</label>
      <input id="journey-month-title" ref="titleInput" v-model="title" maxlength="120"
        placeholder="用一句话概括这个月，留空可清除" :disabled="saving" />
      <p v-if="error" class="save-error" role="alert">{{ error }}</p>
      <footer>
        <button type="submit" class="primary-link" :disabled="saving">{{ saving ? '正在保存…' : '保存标题' }}</button>
        <button type="button" class="quiet-button" :disabled="saving" @click="editing = false">取消</button>
      </footer>
    </form>
    <template v-else>
      <div class="memory-body">
        <div>
          <RecordKind v-if="memory.entry && memory.level !== 'month'" :type="memory.entry.type" />
          <h2>{{ memory.title }}</h2>
          <template v-if="memory.level === 'month' && memory.entry">
            <div class="month-fragment">
              <span>本月片段</span>
              <RecordKind :type="memory.entry.type" />
            </div>
            <h3 v-if="memory.entry.title">{{ memory.entry.title }}</h3>
            <p v-if="memory.entry.snippet">{{ memory.entry.snippet }}</p>
          </template>
          <p v-else-if="memory.status === 'error' || (memory.source !== 'empty' && memory.level !== 'month')">{{ memory.summary }}</p>
        </div>
        <AppImage v-if="memory.cover" class="cover" :src="memory.cover" alt="回忆照片" />
      </div>
      <footer v-if="memory.status === 'ready'">
        <button type="button" class="primary-link" @click="$emit('open')">{{ memory.level === 'day' ? (memory.count ? '查看当天记录（' + memory.count + '）' : '打开这一天') : memory.level === 'year' ? '浏览这一年的月份' : '浏览这个月的日期' }}</button>
        <button v-if="memory.level === 'month'" type="button" class="quiet-button" @click="editTitle">{{ memory.monthTitle ? '编辑月度标题' : '添加月度标题' }}</button>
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
.cover { width:clamp(72px,18vw,122px); }
.month-fragment { display:flex; align-items:center; flex-wrap:wrap; gap:8px; margin-top:16px; color:var(--muted); font-size:13px; }
h3 { margin:6px 0 0; color:var(--ink); font-size:15px; overflow-wrap:anywhere; }
.month-title-form { display:grid; gap:10px; }
.month-title-form input { box-sizing:border-box; width:100%; padding:10px 12px; border:1px solid var(--line-strong); border-radius:8px; background:var(--bg); color:var(--ink); font:inherit; }
.save-error { margin:0; color:var(--danger); }
footer { display:flex; flex-wrap:wrap; gap:8px; padding-top:16px; border-top:1px solid var(--line); }
</style>
