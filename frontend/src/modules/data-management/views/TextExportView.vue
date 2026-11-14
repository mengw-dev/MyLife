<script setup lang="ts">
import { ref } from 'vue'
import { dataApi } from '../api/data.api'

const choices = [
  { key: 'diaries', name: '日记' },
  { key: 'studyRecords', name: '学习记录' },
  { key: 'events', name: '重要事件' },
  { key: 'yearProfiles', name: '年度资料' },
]
const include = ref(choices.map(item => item.key))
const busy = ref(false)
const notice = ref('')
const failed = ref(false)
async function download() {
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
  <section class="export-page">
    <p class="folio-kicker">整理我的记录</p>
    <h1 class="folio-title">导出记录</h1>
    <form class="soft-card export-card" @submit.prevent="download">
      <h2>把文字记录带走</h2>
      <p>下载一份 JSON 文件，内容仅来自当前账号。文件保留文字和关联信息，不包含照片原文件，不能用作完整备份。</p>
      <fieldset :disabled="busy">
        <legend>导出范围</legend>
        <label v-for="item in choices" :key="item.key"><input v-model="include" type="checkbox" :value="item.key"> {{ item.name }}</label>
      </fieldset>
      <p v-if="notice" :class="{ error: failed }" role="status">{{ notice }}</p>
      <button class="primary-link" type="submit" :disabled="busy || !include.length">{{ busy ? '正在准备…' : '下载 JSON' }}</button>
    </form>
  </section>
</template>

<style scoped>
.export-page { max-width: 770px; margin: auto; }
.export-card { display: grid; gap: 14px; justify-items: start; }
.export-card h2 { font: 600 24px var(--font-serif); }
.export-card p { line-height: 1.75; color: var(--muted); }
.export-card .error { color: var(--danger); }
fieldset { display: flex; flex-wrap: wrap; column-gap: 12px; padding: 8px 10px; border: 1px solid var(--line); border-radius: var(--radius); min-inline-size: 0; }
legend { padding: 0 4px; font-weight: 600; }
label { display: inline-flex; gap: 5px; align-items: center; min-height: 36px; }
</style>
