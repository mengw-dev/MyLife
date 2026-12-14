<script setup lang="ts">
import { Upload } from '@element-plus/icons-vue'
import { computed, ref } from 'vue'
import { ApiError } from '@/shared/api/http'
import AppDialog from '@/shared/components/AppDialog.vue'
import { useTimelineStore } from '@/modules/timeline/stores/timeline'
import { dataApi, type ArchiveImportOverview } from './api/data.api'

defineEmits<{ close: [] }>()
const timeline = useTimelineStore()
const file = ref<File>()
const overview = ref<ArchiveImportOverview>()
const busy = ref<'check' | 'import'>()
const error = ref('')
const labels = {
  diaries: '日记', studyRecords: '学习记录', events: '重要事件', knowledgeNotes: '知识笔记',
  knowledgeCategories: '知识分类', lifeStages: '人生阶段', yearProfiles: '年度回顾',
  monthProfiles: '月度回顾', photos: '照片',
}
const countRows = computed(() => Object.entries(labels).map(([key, label]) => ({
  key, label, count: overview.value?.counts[key] ?? 0,
})))

function chooseArchive(event: Event) {
  const input = event.target as HTMLInputElement
  file.value = input.files?.[0]
  overview.value = undefined
  error.value = ''
}

async function checkArchive() {
  if (!file.value || busy.value) return
  if (file.value.size > 324 * 1024 * 1024) {
    error.value = '资料包最大为 324 MiB。'
    return
  }
  error.value = ''
  overview.value = undefined
  busy.value = 'check'
  try {
    const result = await dataApi.inspectArchive(file.value)
    overview.value = result
    // 确认请求可能已提交但响应丢失；重新预检命中回执时同样刷新阅读缓存。
    if (result.imported) timeline.invalidateTimelineData()
  } catch (cause) {
    error.value = cause instanceof Error ? cause.message : '暂时无法检查资料包，请重试。'
  } finally {
    busy.value = undefined
  }
}

async function importArchive() {
  if (!file.value || !overview.value || overview.value.imported || busy.value) return
  const confirmation = overview.value.confirmation
  error.value = ''
  busy.value = 'import'
  try {
    overview.value = await dataApi.importArchive(file.value, confirmation)
    timeline.invalidateTimelineData()
  } catch (cause) {
    if (cause instanceof ApiError && cause.code === 40910) overview.value = undefined
    error.value = cause instanceof Error ? cause.message : '暂时无法确认结果，可以重新检查同一份资料包。'
  } finally {
    busy.value = undefined
  }
}
</script>

<template>
  <AppDialog :icon="Upload" :visible="true" :busy="!!busy" title="导入个人资料" @close="$emit('close')">
    <p>选择 MyLife 导出的完整 ZIP。先核对包内记录和同年月回顾，再确认导入当前账号。</p>
    <label class="archive-file file-choice">
      <span>资料包</span>
      <input type="file" accept=".zip,application/zip" :disabled="!!busy" @change="chooseArchive" />
    </label>
    <button v-if="!overview" class="quiet-button" type="button" :disabled="!file || !!busy" @click="checkArchive">
      {{ busy === 'check' ? '正在上传并检查…' : '检查资料包' }}
    </button>
    <div v-if="overview" class="archive-overview">
      <p v-if="overview.imported" role="status">此资料包已导入，可以前往记录目录或年鉴查看。</p>
      <p v-else>资料包中的日记、笔记、照片等会作为新资料加入当前账号。已有资料会保留。<template v-if="overview.schemaVersion === 1">旧版包可能不含月度回顾或原图校验值。</template></p>
      <dl aria-label="包内记录">
        <div v-for="row in countRows" :key="row.key">
          <dt>{{ row.label }}</dt><dd>{{ row.count }}</dd>
        </div>
      </dl>
      <p v-if="overview.existingPeriods.length">
        {{ overview.imported ? '已保留的原回顾' : '将保留的原回顾' }}（{{ overview.existingPeriods.length }} 个年月）
      </p>
      <ul v-if="overview.existingPeriods.length" class="archive-conflicts">
        <li v-for="period in overview.existingPeriods" :key="period">{{ period }}</li>
      </ul>
    </div>
    <p v-if="error" class="archive-error" role="alert">{{ error }}</p>
    <template #footer>
      <button class="quiet-button" type="button" :disabled="!!busy" @click="$emit('close')">
        {{ overview?.imported ? '完成' : '取消' }}
      </button>
      <button v-if="overview && !overview.imported" class="primary-link" type="button" :disabled="!!busy" @click="importArchive">
        {{ busy === 'import' ? '正在导入…' : '确认导入' }}
      </button>
    </template>
  </AppDialog>
</template>

<style scoped>
.archive-file { display:grid; gap:7px; margin:14px 0; }
.archive-file input { max-width:100%; }
.archive-overview dl { display:grid; grid-template-columns:repeat(auto-fit,minmax(110px,1fr)); gap:8px; margin:14px 0; }
.archive-overview dl div { display:flex; justify-content:space-between; gap:6px; padding:6px 9px; border:1px solid var(--line); border-radius:8px; }
.archive-overview dd { margin:0; font-variant-numeric:tabular-nums; }
.archive-conflicts { max-height:120px; overflow:auto; padding-inline-start:24px; }
.archive-error { margin-block-start:12px; color:var(--danger); }
.primary-link { margin-inline-start:8px; }
</style>
