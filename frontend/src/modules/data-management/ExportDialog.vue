<script setup lang="ts">
import { Download } from '@element-plus/icons-vue'
import { computed, onMounted, onScopeDispose, ref } from 'vue'
import { ApiError } from '@/shared/api/http'
import DateRangeFields from '@/shared/components/DateRangeFields.vue'
import { useResource } from '@/shared/composables/useResource'
import { validDateKey } from '@/shared/utils/date'
import type { KnowledgeCategory } from '@/shared/types/entities'
import { knowledgeApi } from '@/modules/knowledge/api/knowledge.api'
import AppDialog from '@/shared/components/AppDialog.vue'
import { useAuthStore } from '@/stores/auth'
import { accountArchiveAvailable, dataApi, type ArchiveJob, type ExportFormat, type ExportSection } from './api/data.api'

const auth = useAuthStore()

const choices: { key: ExportSection; name: string }[] = [
  { key: 'diaries', name: '日记' },
  { key: 'studyRecords', name: '学习记录' },
  { key: 'events', name: '重要事件' },
  { key: 'yearProfiles', name: '年 / 月回顾' },
  { key: 'knowledge', name: '知识笔记' },
  { key: 'stages', name: '人生阶段' },
]
const include = ref(choices.slice(0, 4).map(item => item.key))
const format = ref<ExportFormat>('json')
const from = ref('')
const to = ref('')
const categoryId = ref('')
const includesKnowledge = computed(() => include.value.includes('knowledge'))
const categories = useResource(async () => {
  void auth.generation
  if (!includesKnowledge.value) return []
  const tree = await knowledgeApi.getCategoryTree()
  function flatten(nodes: KnowledgeCategory[], level = 0): { id: string; label: string }[] {
    return nodes.flatMap(node => [
      { id: node.id, label: '　'.repeat(level) + node.name },
      ...flatten(node.children, level + 1),
    ])
  }
  return flatten(tree)
})
const emit = defineEmits<{ close: [] }>()
const busy = ref<'text' | 'archive' | null>(null)
const notice = ref('')
const failed = ref(false)
const archiveJob = ref<ArchiveJob | null>(null)
const tab = ref<'text' | 'archive'>('text')
function switchTab(next: 'text' | 'archive') {
  tab.value = next
  notice.value = ''
}
const archiveMode = ref<'loading' | 'direct' | 'queue' | 'unavailable'>('loading')
const queueBusy = computed(() => archiveJob.value?.status === 'queued' || archiveJob.value?.status === 'running')
let poll: ReturnType<typeof setTimeout> | undefined
let mounted = true
let jobRequest = 0

function schedulePoll() {
  clearTimeout(poll)
  if (mounted && queueBusy.value) poll = setTimeout(() => void readArchiveJob(), 2500)
}

async function readArchiveJob() {
  const request = ++jobRequest
  clearTimeout(poll)
  try {
    const job = await dataApi.latestArchiveJob()
    if (!mounted || request !== jobRequest) return
    archiveMode.value = 'queue'
    archiveJob.value = job
    schedulePoll()
    return job
  } catch (cause) {
    if (!mounted || request !== jobRequest) return
    archiveMode.value = cause instanceof ApiError && cause.status === 404 ? 'direct' : 'unavailable'
  }
}

async function enqueueArchive() {
  if (busy.value || queueBusy.value) return
  const request = ++jobRequest
  clearTimeout(poll)
  busy.value = 'archive'
  notice.value = ''
  try {
    const job = await dataApi.createArchiveJob()
    if (!mounted || request !== jobRequest) return
    archiveJob.value = job
    schedulePoll()
  } catch (cause) {
    if (!mounted || request !== jobRequest) return
    failed.value = true
    notice.value = cause instanceof Error ? cause.message : '暂时无法创建导出任务。'
  } finally {
    busy.value = null
  }
}

async function downloadReadyArchive(event: MouseEvent) {
  if (event.ctrlKey || event.metaKey || event.altKey || event.shiftKey) return
  event.preventDefault()
  if (busy.value || archiveJob.value?.status !== 'ready') return
  const selected = archiveJob.value.id
  const generation = auth.generation
  busy.value = 'archive'
  notice.value = ''
  try {
    // 弹窗停留期间产物可能已过期，或另一标签页已启动新任务；不静默下载另一份资料。
    const latest = await readArchiveJob()
    if (!mounted || generation !== auth.generation || latest === undefined) return
    if (latest?.id !== selected || latest.status !== 'ready') {
      failed.value = true
      notice.value = latest ? '备份状态已变化，请核对后再下载。' : '备份已过期，请重新生成。'
      return
    }
    window.location.assign(dataApi.archiveJobUrl(selected))
  } finally {
    busy.value = null
  }
}

onMounted(() => { if (accountArchiveAvailable && !auth.user?.trial) void readArchiveJob() })
onScopeDispose(() => { mounted = false; clearTimeout(poll) })
async function downloadRecords(kind: 'text' | 'archive') {
  if (busy.value || (kind === 'text' && !include.value.length)) return
  notice.value = ''
  failed.value = false
  if (kind === 'text' && ((from.value && !validDateKey(from.value)) || (to.value && !validDateKey(to.value))
    || (from.value && to.value && from.value > to.value))) {
    failed.value = true
    notice.value = '请输入有效的日期范围，开始日期须等于或早于结束日期。'
    return
  }
  busy.value = kind
  try {
    if (kind === 'archive') await dataApi.downloadAccountArchive()
    else await dataApi.exportFile({
      format: format.value,
      include: include.value.flatMap<ExportSection>(key => key === 'yearProfiles' ? [key, 'monthProfiles'] : [key]),
      from: from.value || undefined,
      to: to.value || undefined,
      categoryId: includesKnowledge.value ? categoryId.value || undefined : undefined,
    })
    notice.value = '导出文件已交给浏览器下载。'
  } catch (cause) {
    failed.value = true
    notice.value = cause instanceof Error ? cause.message : '导出失败，请重试。'
  } finally { busy.value = null }
}
</script>

<template>
  <AppDialog :icon="Download" visible title="导出记录" width="510px" :busy="!!busy" @close="!busy && emit('close')">
    <div v-if="accountArchiveAvailable && !auth.user?.trial" class="export-tabs" role="group" aria-label="导出范围">
      <button type="button" :disabled="!!busy" :aria-pressed="tab === 'text'" @click="switchTab('text')">按条件导出文字</button>
      <button type="button" :disabled="!!busy" :aria-pressed="tab === 'archive'" @click="switchTab('archive')">完整 ZIP 备份</button>
    </div>
    <fieldset v-if="tab === 'text'" :disabled="!!busy" class="export-options">
      <legend>选择要下载的文字记录</legend>
      <div class="choices">
        <label v-for="item in choices" :key="item.key"><input v-model="include" type="checkbox" :value="item.key">{{ item.name }}</label>
      </div>
      <label class="select-field">文件格式
        <select v-model="format"><option value="json">JSON</option><option value="markdown">Markdown</option></select>
      </label>
      <DateRangeFields v-model:from="from" v-model:to="to" />
      <div v-if="includesKnowledge">
        <label class="select-field">知识分类
          <select v-model="categoryId" :disabled="categories.loading.value || !!categories.error.value">
            <option value="">全部分类</option>
            <option v-if="categoryId && !categories.data.value?.some(category => category.id === categoryId)" :value="categoryId">原选分类</option>
            <option v-for="category in categories.data.value" :key="category.id" :value="category.id">{{ category.label }}</option>
          </select>
        </label>
        <button v-if="categories.error.value" type="button" class="quiet-button" @click="categories.retry">重试加载分类</button>
        <small>所选分类包含它的所有子分类。</small>
      </div>
    </fieldset>
    <p v-if="tab === 'text'">文字文件不含照片原件。</p>
    <div v-else class="zip-summary">
    <h3>备份正式记录和照片</h3>
    <p>文字导出的筛选条件不会限制备份范围。</p>
    <p v-if="archiveMode === 'loading'" role="status">正在读取备份状态…</p>
    <p v-if="accountArchiveAvailable && !auth.user?.trial">含照片原件及关联，不含草稿和最近删除的记录。</p>
    <p v-if="archiveMode === 'queue' && queueBusy" role="status">完整 ZIP 正在准备，可以稍后回来下载。</p>
    <p v-else-if="archiveMode === 'queue' && archiveJob?.status === 'failed'" role="alert">{{ archiveJob.error || '资料包生成失败。' }}</p>
    <button v-if="archiveMode === 'unavailable'" type="button" class="quiet-button" @click="readArchiveJob">重新读取导出状态</button>
    </div>
    <p>本次导出不包含年鉴封面、扉页寄语、折角书签和日记「后来」。</p>
    <p v-if="notice" role="status" :class="{error:failed}">{{ notice }}</p>
    <template #footer>
      <button type="button" class="quiet-button" :disabled="!!busy" @click="emit('close')">关闭</button>
      <button type="button" v-if="tab === 'text'" class="primary-link" :disabled="!!busy || !include.length" @click="downloadRecords('text')">{{ busy === 'text' ? '准备中…' : '下载所选记录' }}</button>
      <button v-else-if="archiveMode === 'direct'" type="button" class="primary-link" :disabled="!!busy" @click="downloadRecords('archive')">{{ busy === 'archive' ? '准备中…' : '下载完整 ZIP' }}</button>
      <template v-else-if="archiveMode === 'queue'">
        <a v-if="archiveJob?.status === 'ready'" class="primary-link" :href="dataApi.archiveJobUrl(archiveJob.id)" @click="downloadReadyArchive">下载完整 ZIP</a>
        <button type="button" :class="archiveJob?.status === 'ready' ? 'quiet-button' : 'primary-link'" :disabled="!!busy || queueBusy" @click="enqueueArchive">
          {{ archiveJob?.status === 'ready' ? '重新生成 ZIP' : '生成完整 ZIP' }}
        </button>
      </template>
    </template>
  </AppDialog>
</template>

<style scoped>
fieldset { border: 0; padding: 0; min-width: 0; }
.export-options { display: grid; gap: 12px; }
legend { margin-bottom: 12px; color: var(--ink); }
.choices { display: grid; grid-template-columns: 1fr 1fr; gap: 8px; }
.choices label { display: flex; gap: 8px; align-items: center; padding: 10px; border-radius: 8px; border: 1px solid var(--line); cursor: pointer; }
.choices label:has(:checked) { background: var(--accent-soft); }
.select-field { display: grid; gap: 6px; font-size: 14px; color: var(--ink-2); }
select { width: 100%; min-height: 38px; padding: 6px 9px; border: 1px solid var(--line-strong); border-radius: var(--radius); background: var(--bg); color: var(--ink); font: inherit; }
small { color: var(--muted); }
input { accent-color:var(--accent-deep); }
p { color:var(--muted); margin-top:14px; line-height:1.6; }
.error { color:var(--danger); }
.primary-link { margin-inline-start:8px; }
.export-tabs { display:flex; gap:20px; border-bottom:1px solid var(--line); margin-bottom:20px; }
.export-tabs button { min-height:44px; background:none; border:0; color:var(--muted); border-bottom:2px solid transparent; }
.export-tabs button[aria-pressed="true"] { color:var(--accent-deep); border-color:currentColor; }
.zip-summary { display:grid; gap:10px; padding-block:12px; color:var(--ink-2); line-height:1.8; }
.zip-summary h3 { font:600 20px/1.5 var(--font-serif); }
</style>
