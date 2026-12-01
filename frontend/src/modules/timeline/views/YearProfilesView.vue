<script setup lang="ts">
import { computed, ref, watch } from 'vue'
import { del, get, put } from '@/shared/api/http'
import type { YearProfile } from '@/shared/types/entities'
import ReviewNavigation from '../components/ReviewNavigation.vue'
import AttachmentPicker from '@/shared/components/AttachmentPicker.vue'
import ResourceState from '@/shared/components/ResourceState.vue'
import { useResource } from '@/shared/composables/useResource'
import { useUnsavedGuard } from '@/shared/composables/useUnsavedGuard'
import { useTimelineStore } from '../stores/timeline'
import { ElDropdown, ElDropdownItem, ElDropdownMenu, ElMessageBox, ElSelect, ElOption } from 'element-plus'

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
  if (hasUnsavedChanges()) {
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
function hasUnsavedChanges() {
  const original = data.value?.find(row => row.year === year.value)
  return title.value !== (original?.title ?? '') || summary.value !== (original?.summary ?? '')
    || cover.value[0] !== (original?.coverMediaId ?? undefined)
}
useUnsavedGuard(() => uploading.value || busy.value || hasUnsavedChanges())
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
    notice.value = '年度回顾已保存。'
    timeline.invalidateTimelineData()
    retry()
  } catch { /* The request layer displays the error. */ }
  finally { busy.value = false }
}

async function confirmYearProfileDeletion() {
  if (busy.value || uploading.value) return
  const selected = year.value
  try {
    await ElMessageBox.confirm(`删除 ${selected} 年的标题、回顾和封面关联？当年的各类记录会保留。`, '删除年度回顾',
      { type: 'warning', confirmButtonText: '删除回顾', cancelButtonText: '取消' })
  } catch { return }
  busy.value = true
  try {
    await del('/year-profiles/' + selected)
    notice.value = '年度回顾已删除。'
    timeline.invalidateTimelineData()
    retry()
  } catch { /* The request layer displays the error. */ }
  finally { busy.value = false }
}
</script>

<template>
  <section class="annual-page scroll-page">
    <header class="workspace-heading">
      <h1>年度回顾</h1>
      <RouterLink class="timeline-link" :to="{ path: '/timeline', query: { center: year + '-01-01', scale: '.65' } }">在时间线上查看 →</RouterLink>
    </header>
    <ReviewNavigation active="year" />
    <ResourceState :loading="loading" :error="error" @retry="retry">
      <form class="annual-form workspace-panel" @submit.prevent="saveYearProfile">
        <div class="year-title">
          <div class="field">
            <label for="review-year">年份</label>
            <ElSelect id="review-year" filterable :model-value="year" :disabled="busy || uploading"
              placeholder="选择或输入年份" :filter-method="(term: string) => yearSearch = term"
              @visible-change="yearSearch = ''" @change="chooseYear">
              <ElOption v-for="item in availableYears" :key="item" :value="item" :label="item + ' 年'">
                <span>{{ item }} 年</span><small class="year-status">{{ savedYears.has(item) ? '✓ 已写' : '未写' }}</small>
              </ElOption>
            </ElSelect>
          </div>
          <label class="field">年度标题<input v-model="title" maxlength="120" :disabled="busy" placeholder="这一年的章节名"></label>
        </div>
        <label class="field">回顾正文<textarea v-model="summary" maxlength="10000" rows="4" :disabled="busy" placeholder="这一年，有哪些事想留下？"></textarea></label>
        <section class="cover-panel" aria-labelledby="cover-heading">
          <h2 id="cover-heading">年度封面</h2>
          <AttachmentPicker v-model="cover" :limit="1" ratio="4 / 3" :disabled="busy" @uploading="uploading = $event" />
        </section>
        <footer class="annual-actions">
          <span role="status">{{ notice }}</span>
          <ElDropdown v-if="savedYears.has(year)" trigger="click" @command="confirmYearProfileDeletion">
            <button type="button" class="workspace-action" :disabled="busy || uploading" aria-label="更多操作">···</button>
            <template #dropdown><ElDropdownMenu><ElDropdownItem>删除这篇回顾</ElDropdownItem></ElDropdownMenu></template>
          </ElDropdown>
          <button type="submit" class="primary-link" :disabled="!data || !!error || loading || busy || uploading || !isSelectedYearValid()">{{ busy ? '处理中…' : '保存回顾' }}</button>
        </footer>
      </form>
    </ResourceState>
  </section>
</template>

<style scoped>
.annual-page { max-width:740px; margin-inline:auto; }
.timeline-link { color:var(--accent-deep); font:var(--type-meta); padding-block:8px; }
.timeline-link:hover { text-decoration:underline; }
.annual-form { display:grid; gap:20px; padding:clamp(18px,3vw,32px); }
.year-title { display:grid; grid-template-columns:135px minmax(0,1fr); gap:16px; }
.field { display:grid; min-width:0; gap:7px; align-content:start; font:500 14px/1.5 var(--font-sans); }
.field input,.field textarea { width:100%; box-sizing:border-box; padding:9px 12px; border:1px solid var(--line-strong); border-radius:8px; font:400 16px/1.55 var(--font-sans); color:var(--ink); background:var(--surface); }
.field :deep(.el-select__wrapper) { min-height:45px; }
.field textarea { min-height:7em; resize:vertical; font: var(--type-reading); }
.year-status { float:right; margin-inline-start:18px; font-size:12px; color:var(--muted); }
.cover-panel h2 { margin:0 0 8px; font:500 14px/1.5 var(--font-sans); }
.cover-panel :deep(.attachments) { display:grid; align-content:center; align-items:center; justify-items:start; gap:3px 14px; }
.cover-panel :deep(.attachments:has(.attached-grid)) { grid-template-columns:auto minmax(0,1fr); }
.cover-panel :deep(.attached-grid) { grid-column:1; grid-row:1 / span 3; grid-template-columns:96px; margin:0; }
.cover-panel :deep(.attachment-hint) { margin:0; }
.annual-actions { display:flex; align-items:center; justify-content:flex-end; gap:10px; padding-top:16px; border-top:1px solid var(--line); }
.annual-actions [role=status] { margin-right:auto; color:var(--muted); font:var(--type-meta); }
@media (max-width:520px) {
  .year-title { grid-template-columns:minmax(0,1fr); }
  .field .el-select { max-width:150px; }
}
</style>
