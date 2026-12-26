<script setup lang="ts">
import { displayTimestamp } from '@/shared/utils/date'
import AppPopover from '@/shared/components/AppPopover.vue'
import RecordKind from '@/shared/components/RecordKind.vue'
import { onMounted, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { ApiError } from '@/shared/api/http'
import AppPagination from '@/shared/components/AppPagination.vue'
import CollectionEmpty from '@/shared/components/CollectionEmpty.vue'
import AppLoading from '@/shared/components/AppLoading.vue'
import { useAuthStore } from '@/stores/auth'
import CatalogToolHeader from '@/shared/components/CatalogToolHeader.vue'
import { useLatestPage } from '@/shared/composables/useLatestPage'
import { useTimelineStore } from '@/modules/timeline/stores/timeline'
import { deletedRecordApi, type DeletedRecord } from '../api/deleted-record.api'

const labels = { diary: '日记', study: '学习记录', event: '重要事件', note: '知识笔记' }
const auth = useAuthStore()
const timeline = useTimelineStore()
const { records, total, loading, failed, loadPage } = useLatestPage<DeletedRecord>()
const page = ref(1)
const pageSize = ref(20)
const busy = ref(false)
async function load() {
  await loadPage(() => deletedRecordApi.list(page.value, pageSize.value))
  const lastPage = Math.max(1, Math.ceil(total.value / pageSize.value))
  if (!failed.value && page.value > lastPage) {
    page.value = lastPage
    await loadPage(() => deletedRecordApi.list(page.value, pageSize.value))
  }
}
function changePage(next: { page: number; pageSize: number }) {
  page.value = next.page
  pageSize.value = next.pageSize
  void load()
}
async function act(record: DeletedRecord, restore: boolean) {
  if (busy.value) return
  busy.value = true
  try {
    if (restore) {
      const result = await deletedRecordApi.restore(record.id)
      timeline.invalidateTimelineData()
      const changes = []
      if (result?.missingMediaCount) changes.push(`有 ${result.missingMediaCount} 张照片已不存在`)
      if (result?.categoryChanged) changes.push('原分类已不存在，笔记已移至「已恢复笔记」')
      if (changes.length) ElMessage.warning('记录已恢复，' + changes.join('；'))
      else ElMessage.success('记录已恢复')
    } else {
      try {
        await ElMessageBox.confirm('彻底删除「' + (record.title || labels[record.recordType]) + '」后无法恢复。',
          '彻底删除记录', { confirmButtonClass: 'danger-confirm', confirmButtonText: '彻底删除', cancelButtonText: '取消', type: 'warning' })
      } catch { return }
      await deletedRecordApi.remove(record.id)
      ElMessage.success('已彻底删除')
    }
    await load()
  } catch (cause) {
    // 可能已过期，或另一个标签页已处理这条记录。
    if (cause instanceof ApiError && cause.status === 404) await load()
  } finally {
    busy.value = false
  }
}
onMounted(() => { if (!auth.user?.trial) void load() })
</script>

<template>
  <section class="trash-page scroll-page">
    <CatalogToolHeader title="最近删除" :count="total ? total + ' 条记录' : undefined" />
    <p v-if="records.length" class="retention">删除后保留 30 天，到期自动清理。</p>
    <CollectionEmpty v-if="auth.user?.trial" illustration="clock" title="体验模式不保留已删除的记录"
      description="在体验模式下删除的记录无法恢复。" />
    <AppLoading v-else-if="loading && !records.length" text="正在读取最近删除的记录…" />
    <div v-else-if="failed" role="alert">暂时无法读取记录。<button class="quiet-button" @click="load">重试</button></div>
    <CollectionEmpty v-else-if="!records.length" illustration="clock" title="最近没有删除的记录"
      description="删除的记录会在这里保留 30 天，到期自动清理。" />
    <ul :inert="loading" :aria-busy="loading" v-else class="trash-list scroll-content">
      <li v-for="row in records" :key="row.id">
        <div><span v-if="row.recordType === 'note'" class="kind">知识笔记</span>
          <RecordKind v-else :type="row.recordType" />
          <h2>{{ row.title || '无标题' }}</h2>
          <p>{{ displayTimestamp(row.deletedAt) }} 删除 · {{ displayTimestamp(row.expiresAt) }} 到期</p>
        </div>
        <div class="actions">
          <button class="quiet-button" type="button" :disabled="busy" @click="act(row, true)">恢复</button>
          <AppPopover title="记录操作" :width="164" compact>
            <template #trigger>更多</template>
            <template #default="{ close }">
              <button class="quiet-button danger" type="button" :disabled="busy" @click="close(); act(row, false)">彻底删除</button>
            </template>
          </AppPopover>
        </div>
      </li>
    </ul>
    <AppPagination :inert="loading" :page="page" :page-size="pageSize" :total="total" @change="changePage" />
  </section>
</template>

<style scoped>
.retention, .trash-list p, .kind { color:var(--muted); font:var(--type-meta); }
.retention { margin-bottom:18px; }
.trash-list {
  list-style: none;
  margin: 0;
  padding: 0 clamp(16px, 3vw, 30px);
  border: 1px solid var(--line);
  border-radius: var(--radius-card);
  background: var(--surface);
}
.trash-list li:last-child { border-bottom: 0; }
.trash-list .quiet-button { border: 1px solid var(--line); border-radius: 999px; padding-inline: 16px; }
.trash-list li { display:flex; flex-wrap:wrap; align-items:center; justify-content:space-between; gap:12px; padding:16px 0; border-bottom:1px solid var(--line); }
.trash-list h2 { margin:4px 0; overflow-wrap:anywhere; font:600 20px/1.5 var(--font-serif); }
.actions { display:flex; gap:8px; }
.danger { width:100%; min-height:44px; border:0; color:var(--danger); }
</style>
