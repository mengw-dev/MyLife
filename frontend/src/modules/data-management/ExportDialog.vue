<script setup lang="ts">
import { ref } from 'vue'
import AppDialog from '@/shared/components/AppDialog.vue'
import { useAuthStore } from '@/stores/auth'
import { accountArchiveAvailable, dataApi } from './api/data.api'

const auth = useAuthStore()

const choices = [
  { key: 'diaries', name: '日记' },
  { key: 'studyRecords', name: '学习记录' },
  { key: 'events', name: '重要事件' },
  { key: 'yearProfiles', name: '年度回顾' },
]
const include = ref(choices.map(item => item.key))
const emit = defineEmits<{ close: [] }>()
const busy = ref<'json' | 'archive' | null>(null)
const notice = ref('')
const failed = ref(false)
async function downloadRecords(format: 'json' | 'archive') {
  if (busy.value || (format === 'json' && !include.value.length)) return
  busy.value = format
  notice.value = ''
  failed.value = false
  try {
    if (format === 'archive') await dataApi.downloadAccountArchive()
    else await dataApi.exportFile({ format: 'json', include: [...include.value] })
    notice.value = '导出文件已交给浏览器下载。'
  } catch (cause) {
    failed.value = true
    notice.value = cause instanceof Error ? cause.message : '导出失败，请重试。'
  } finally { busy.value = null }
}
</script>

<template>
  <AppDialog visible title="导出记录" width="450px" @close="!busy && emit('close')">
    <fieldset :disabled="!!busy">
      <legend>选择要下载的文字记录</legend>
      <label v-for="item in choices" :key="item.key"><input v-model="include" type="checkbox" :value="item.key">{{ item.name }}</label>
    </fieldset>
    <p v-if="accountArchiveAvailable && !auth.user?.trial">完整 ZIP 含文字、知识笔记、人生阶段、照片原件和关联信息。</p>
    <p v-else>JSON 文件包含文字与关联信息，照片原件需单独保存。</p>
    <p v-if="notice" role="status" :class="{error:failed}">{{ notice }}</p>
    <template #footer>
      <button type="button" class="quiet-button" :disabled="!!busy" @click="emit('close')">关闭</button>
      <button type="button" class="quiet-button" :disabled="!!busy || !include.length" @click="downloadRecords('json')">{{ busy === 'json' ? '准备中…' : '下载 JSON' }}</button>
      <button v-if="accountArchiveAvailable && !auth.user?.trial" type="button" class="primary-link" :disabled="!!busy" @click="downloadRecords('archive')">{{ busy === 'archive' ? '准备中…' : '下载完整 ZIP' }}</button>
    </template>
  </AppDialog>
</template>

<style scoped>
fieldset { border:0; padding:0; display:grid; grid-template-columns:1fr 1fr; gap:8px; }
legend { margin-bottom:12px; color:var(--ink); }
label { display:flex; gap:8px; align-items:center; padding:12px; border-radius:8px; border:1px solid var(--line); cursor:pointer; }
label:has(:checked) { background:var(--accent-soft); }
input { accent-color:var(--accent-deep); }
p { color:var(--muted); margin-top:14px; line-height:1.6; }
.error { color:var(--danger); }
.primary-link { margin-inline-start:8px; }
</style>
