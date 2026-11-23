<script setup lang="ts">
import { computed, ref, watch } from 'vue'
import { del, get, put } from '@/shared/api/http'
import type { YearProfile } from '@/shared/types/entities'
import AttachmentPicker from '@/shared/components/AttachmentPicker.vue'
import ResourceState from '@/shared/components/ResourceState.vue'
import { useResource } from '@/shared/composables/useResource'
import { useTimelineStore } from '../stores/timeline'
import { ElMessageBox, ElSelect, ElOption } from 'element-plus'

const { data, error, loading, retry } = useResource(() => get<YearProfile[]>('/year-profiles', undefined, { quiet: true }))
const timeline = useTimelineStore()
const year = ref(new Date().getFullYear())
const yearSearch = ref('')
const savedYears = computed(() => new Set(data.value?.map(row => row.year) ?? []))
const availableYears = computed(() => {
  const current = new Date().getFullYear()
  const years = new Set([...savedYears.value, year.value])
  for (let y = current - 100; y <= current + 5; y++) years.add(y)
  const term = yearSearch.value.trim()
  if (/^[1-9][0-9]{3}$/.test(term)) years.add(Number(term))
  return [...years].filter(y => String(y).includes(term)).sort((a, b) => b - a)
})
async function chooseYear(next: number) {
  if (year.value === next || busy.value || uploading.value) return
  const original = data.value?.find(row => row.year === year.value)
  const changed = title.value !== (original?.title ?? '') || summary.value !== (original?.summary ?? '')
    || cover.value[0] !== (original?.coverMediaId ?? undefined)
  if (changed) {
    try {
      await ElMessageBox.confirm('切换年份会放弃本年尚未保存的修改。', '切换年份',
        { confirmButtonText: '放弃并切换', cancelButtonText: '继续编辑' })
    } catch { return }
  }
  year.value = next
}
const title = ref('')
const summary = ref('')
const cover = ref<string[]>([])
const busy = ref(false)
const uploading = ref(false)
const notice = ref('')
const isSelectedYearValid = () => Number.isInteger(year.value) && year.value >= 1000 && year.value <= 9999
watch(year, () => { notice.value = '' })
watch([year, data], ([selected, rows]) => {
  const current = rows?.find(row => row.year === selected)
  title.value = current?.title ?? ''
  summary.value = current?.summary ?? ''
  cover.value = current?.coverMediaId ? [current.coverMediaId] : []
}, { immediate: true })

async function saveYearProfile() {
  if (!isSelectedYearValid() || busy.value || uploading.value) return
  busy.value = true
  notice.value = ''
  try {
    await put('/year-profiles/' + year.value, { title: title.value.trim() || null, summary: summary.value.trim() || null, coverMediaId: cover.value[0] ?? null })
    notice.value = '年度资料已保存。'
    timeline.invalidateTimelineData()
    retry()
  } catch { /* The request layer displays the error. */ }
  finally { busy.value = false }
}

async function confirmYearProfileDeletion() {
  if (busy.value || uploading.value) return
  const selected = year.value
  try {
    await ElMessageBox.confirm('删除年度标题、简介和封面关联？当年的日记、学习记录和事件会保留。', '删除年度资料', { type: 'warning' })
  } catch { return }
  busy.value = true
  try {
    await del('/year-profiles/' + selected)
    notice.value = '年度资料已删除。'
    timeline.invalidateTimelineData()
    retry()
  } catch { /* The request layer displays the error. */ }
  finally { busy.value = false }
}
</script>

<template>
  <section class="scroll-page">
    <header class="workspace-heading">
      <div><h1>年度回顾</h1><p class="intro">为这一年写下标题和回顾，选一张时间线上的封面。</p></div>
      <div class="actions">
        <RouterLink :to="{ path: '/timeline', query: isSelectedYearValid() ? { center: year + '-01-01', scale: '.65' } : {} }">在时间线上查看</RouterLink>
        <button type="submit" form="year-profile" class="primary-link" :disabled="!data || !!error || loading || busy || uploading || !isSelectedYearValid()">{{ busy ? '处理中…' : '保存回顾' }}</button>
      </div>
    </header>
    <ResourceState :loading="loading" :error="error" @retry="retry">
      <form id="year-profile" class="workspace-columns year-layout scroll-content" @submit.prevent="saveYearProfile">
        <section class="workspace-panel editor">
        <div class="year-select">
          <label for="review-year">选择年份</label>
          <ElSelect id="review-year" filterable :model-value="year" :disabled="busy || uploading"
            placeholder="选择或输入年份" :filter-method="(term: string) => yearSearch = term"
            @visible-change="yearSearch = ''" @change="chooseYear">
            <ElOption v-for="item in availableYears" :key="item" :value="item" :label="item + ' 年'">
              <span>{{ item }} 年</span><small class="year-status">{{ savedYears.has(item) ? '✓ 已写' : '未写' }}</small>
            </ElOption>
          </ElSelect>
        </div>
        <label>年度标题<input v-model="title" maxlength="120" :disabled="busy" placeholder="这一年的章节名"></label>
        <label>年度回顾<textarea v-model="summary" maxlength="10000" rows="4" :disabled="busy" placeholder="这一年，有哪些事想留下？"></textarea></label>
        </section>
        <section class="workspace-panel cover-panel"><h2>年度封面</h2>
          <AttachmentPicker v-model="cover" :limit="1" :disabled="busy" @uploading="uploading = $event" />
        </section>
      </form>
      <footer><p role="status">{{ notice }}</p>
        <button v-if="data?.some(item => item.year === year)" type="button" class="remove-year" :disabled="busy || uploading" @click="confirmYearProfileDeletion">删除这篇回顾</button>
      </footer>
    </ResourceState>
  </section>
</template>

<style scoped>
.actions,.year-select,footer { display:flex; align-items:center; flex-wrap:wrap; gap:12px; }
.actions a { font-size:14px; color:var(--accent-deep); padding:8px; }
.editor { display:grid; gap:20px; }
.editor label { display:grid; gap:8px; font:500 14px/1.5 var(--font-sans); }
.editor input,.editor select,.editor textarea { padding:10px 12px; width:100%; font:16px/1.6 var(--font-sans); color:var(--ink); background:var(--bg); border:1px solid var(--line-strong); border-radius:8px; }
.editor textarea { min-height:9em; resize:vertical; }
.year-select label { width:min(145px,100%); }
footer { justify-content:space-between; margin-top:14px; color:var(--muted); font-size:14px; }
.remove-year { background:none; border:none; color:var(--muted); cursor:pointer; padding:8px; }
.remove-year:hover { color:var(--danger); }
.year-layout { align-items:stretch; }
.year-select { display:grid; gap:8px; width:min(100%,240px); }
.year-status { float:right; margin-inline-start:18px; font-size:12px; color:var(--muted); }
.intro { margin-top:8px; color:var(--muted); font-size:14px; }
.cover-panel :deep(.attached-grid) { grid-template-columns:minmax(0,1fr); max-width:320px; }
.cover-panel :deep(.attached-item) { max-width:100%; }
</style>
