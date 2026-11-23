<script setup lang="ts">
import { ref } from 'vue'
import AppDialog from '@/shared/components/AppDialog.vue'
import { dataApi } from './api/data.api'

const choices = [
  { key: 'diaries', name: '日记' },
  { key: 'studyRecords', name: '学习记录' },
  { key: 'events', name: '重要事件' },
  { key: 'yearProfiles', name: '年度回顾' },
]
const include = ref(choices.map(item => item.key))
const emit = defineEmits<{ close: [] }>()
const busy = ref(false)
const notice = ref('')
const failed = ref(false)
async function downloadSelectedRecords() {
  if (busy.value || !include.value.length) return
  busy.value = true
  notice.value = ''
  failed.value = false
  try {
    await dataApi.exportFile({ format: 'json', include: [...include.value] })
    notice.value = '导出文件已交给浏览器下载。'
  } catch (cause) {
    failed.value = true
    notice.value = cause instanceof Error ? cause.message : '导出失败，请重试。'
  } finally { busy.value = false }
}
</script>

<template>
  <AppDialog visible title="导出记录" width="450px" @close="!busy && emit('close')">
    <fieldset :disabled="busy">
      <legend>选择要下载的内容</legend>
      <label v-for="item in choices" :key="item.key"><input v-model="include" type="checkbox" :value="item.key">{{ item.name }}</label>
    </fieldset>
    <p>JSON 文件包含文字与关联信息，照片原件需单独保存。</p>
    <p v-if="notice" role="status" :class="{error:failed}">{{ notice }}</p>
    <template #footer>
      <button type="button" class="quiet-button" :disabled="busy" @click="emit('close')">关闭</button>
      <button type="button" class="primary-link" :disabled="busy || !include.length" @click="downloadSelectedRecords">{{ busy ? '准备中…' : '下载 JSON' }}</button>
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
