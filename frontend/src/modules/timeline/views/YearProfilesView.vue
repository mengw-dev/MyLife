<script setup lang="ts">
import { ref, watch } from 'vue'
import { del, get, put } from '@/shared/api/http'
import type { YearProfile } from '@/shared/types/entities'
import AttachmentPicker from '@/shared/components/AttachmentPicker.vue'
import ResourceState from '@/shared/components/ResourceState.vue'
import { useResource } from '@/shared/composables/useResource'
import { useTimelineStore } from '../stores/timeline'
import { ElMessageBox } from 'element-plus'

const { data, error, loading, retry } = useResource(() => get<YearProfile[]>('/year-profiles', undefined, { quiet: true }))
const timeline = useTimelineStore()
const year = ref(new Date().getFullYear())
const title = ref('')
const summary = ref('')
const cover = ref<string[]>([])
const busy = ref(false)
const uploading = ref(false)
const notice = ref('')
const valid = () => Number.isInteger(year.value) && year.value >= 1000 && year.value <= 9999
watch([year, data], ([selected, rows]) => {
  const current = rows?.find(row => row.year === selected)
  title.value = current?.title ?? ''
  summary.value = current?.summary ?? ''
  cover.value = current?.coverMediaId ? [current.coverMediaId] : []
}, { immediate: true })

async function save() {
  if (!valid() || busy.value || uploading.value) return
  busy.value = true
  notice.value = ''
  try {
    await put('/year-profiles/' + year.value, { title: title.value.trim() || null, summary: summary.value.trim() || null, coverMediaId: cover.value[0] ?? null })
    notice.value = '年度资料已保存。'
    timeline.refreshCurrent()
    retry()
  } catch { /* The request layer displays the error. */ }
  finally { busy.value = false }
}

async function remove() {
  if (busy.value || uploading.value) return
  const selected = year.value
  try {
    await ElMessageBox.confirm('删除年度标题、简介和封面关联？当年的日记、学习记录和事件会保留。', '删除年度资料', { type: 'warning' })
  } catch { return }
  busy.value = true
  try {
    await del('/year-profiles/' + selected)
    notice.value = '年度资料已删除。'
    timeline.refreshCurrent()
    retry()
  } catch { /* The request layer displays the error. */ }
  finally { busy.value = false }
}
</script>

<template>
  <section class="manage-sheet">
    <p class="folio-kicker">整理我的记录</p>
    <h1 class="folio-title">年度资料</h1>
    <ResourceState :loading="loading" :error="error" @retry="retry">
      <form class="editor-fields soft-card" @submit.prevent="save">
        <p class="text-muted">为某一年写一个标题和几句回顾。照片可以留空。</p>
        <label>年份<input v-model.number="year" type="number" min="1000" max="9999" step="1" required :disabled="busy || uploading"></label>
        <div v-if="data?.length" class="year-options">
          <button v-for="item in data" :key="item.year" type="button" class="quiet-button"
            :disabled="busy || uploading" :aria-pressed="year === item.year" @click="year = item.year">{{ item.year }} 年</button>
        </div>
        <label>年度标题<input v-model="title" maxlength="120" :disabled="busy" placeholder="这一年的章节名"></label>
        <label>年度简介<textarea v-model="summary" maxlength="10000" rows="5" :disabled="busy" placeholder="有哪些时刻值得慢慢想起？"></textarea></label>
        <div><span class="field-label">年度封面</span><AttachmentPicker v-model="cover" :limit="1" :disabled="busy" @uploading="uploading = $event" /></div>
        <p v-if="notice" role="status">{{ notice }}</p>
        <div class="form-footer">
          <button v-if="data?.some(item => item.year === year)" type="button" class="quiet-button" :disabled="busy || uploading" @click="remove">删除年度资料</button>
          <button type="submit" class="primary-link" :disabled="busy || uploading || !valid()">保存年度资料</button>
        </div>
      </form>
    </ResourceState>
  </section>
</template>

<style scoped>
.manage-sheet { max-width: 770px; margin: auto; }
.editor-fields { display: grid; gap: 14px; }
.editor-fields label { display: grid; gap: 5px; color: var(--ink-2); font-weight: 600; }
.editor-fields input, .editor-fields textarea { width: 100%; padding: 9px 11px; font: inherit; font-weight: 400; color: var(--ink); background: var(--bg); border: 1px solid var(--line-strong); border-radius: var(--radius); }
.editor-fields input[type=number] { max-width: 145px; }
.form-footer, .year-options { display: flex; gap: 7px; flex-wrap: wrap; }
.form-footer { justify-content: flex-end; }
</style>
