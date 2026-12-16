<script setup lang="ts">
import CoverSwitch from './CoverSwitch.vue'
import { ref } from 'vue'
import { ApiError } from '@/shared/api/http'
import { ElMessage } from 'element-plus'
import AppDialog from '@/shared/components/AppDialog.vue'
import { useAuthStore } from '@/stores/auth'
import { useUnsavedGuard } from '@/shared/composables/useUnsavedGuard'
import { yearbookApi, type Cover } from '../api/yearbook.api'

const auth = useAuthStore()
const opened = ref(false), busy = ref(false), error = ref('')
const title = ref(''), dedication = ref('')
const saved = ref<Cover>()
const latest = ref<Cover>()
const conflict = ref(false)
const confirmDiscard = useUnsavedGuard(() => opened.value && !!saved.value &&
  (title.value !== saved.value.title || dedication.value !== saved.value.dedication))

async function closeEditor(done?: () => void) {
  if (busy.value || !await confirmDiscard()) return
  if (done) done()
  else opened.value = false
}

async function edit() {
  const generation = auth.generation
  busy.value = opened.value = true
  saved.value = undefined
  latest.value = undefined
  conflict.value = false
  error.value = ''
  try {
    const { cover } = await yearbookApi.cover()
    if (generation !== auth.generation) return
    saved.value = cover
    title.value = cover.title
    dedication.value = cover.dedication
  } catch { error.value = '暂时无法读取封面。' }
  finally { busy.value = false }
}
async function readLatest() {
  if (busy.value) return
  const generation = auth.generation
  busy.value = true
  try {
    const { cover } = await yearbookApi.cover()
    if (generation === auth.generation) latest.value = cover
  } catch {
    error.value = '暂时无法读取最新封面，你的输入仍在。'
  } finally { busy.value = false }
}

function acceptLatest() {
  if (!latest.value || !saved.value) return
  if (title.value === saved.value.title) title.value = latest.value.title
  if (dedication.value === saved.value.dedication) dedication.value = latest.value.dedication
  saved.value = latest.value
  latest.value = undefined
  conflict.value = false
  error.value = ''
}

async function save() {
  if (!saved.value || busy.value || conflict.value || !title.value.trim()) return
  busy.value = true
  error.value = ''
  const generation = auth.generation
  try {
    await yearbookApi.saveCover({
      title: title.value.trim(), dedication: dedication.value.trim(), expectedVersion: saved.value.version,
    })
    if (generation !== auth.generation) return
    opened.value = false
    ElMessage.success('已保存，可在年鉴的「浏览选项」中翻到封面')
  } catch (cause) {
    conflict.value = cause instanceof ApiError && cause.code === 40901
    error.value = cause instanceof Error ? cause.message : '未能保存，请重试。'
  } finally { busy.value = false }
}
</script>

<template>
  <CoverSwitch class="preference" />
  <button type="button" class="edit" @click="edit">封面与扉页 <span>编辑书名和寄语 ›</span></button>
  <AppDialog :visible="opened" title="封面与扉页" :busy="busy" :before-close="closeEditor" @close="opened = false">
    <p v-if="error" role="alert">{{ error }}</p>
    <button v-if="!saved && !busy" class="quiet-button" @click="edit">重新读取</button>
    <p v-else-if="!saved">正在读取封面…</p>
    <form v-else class="cover-editor" @submit.prevent="save">
      <label>书名<input v-model="title" :disabled="busy" required maxlength="24"></label>
      <small>封面年份随最早和最晚的记录变化。</small>
      <label>扉页寄语<textarea v-model="dedication" :disabled="busy" rows="6" maxlength="500" placeholder="写给未来的自己…" /></label>
      <section v-if="latest" role="status">
        <strong>最新书名：{{ latest.title }}</strong>
        <p>最新寄语：{{ latest.dedication || '尚未填写' }}</p>
        <button type="button" class="quiet-button" @click="acceptLatest">已核对，保留我修改的字段</button>
      </section>
      <button v-else-if="conflict" type="button" class="quiet-button" :disabled="busy" @click="readLatest">查看最新封面</button>
      <footer>
        <button type="button" class="quiet-button" :disabled="busy" @click="closeEditor()">取消</button>
        <button class="primary-link" :disabled="busy || conflict || !title.trim()">保存封面</button>
      </footer>
    </form>
  </AppDialog>
</template>

<style scoped>
.preference { margin-top:12px; border-top:1px solid var(--line); padding-block:8px }
.edit,footer { display:flex; align-items:center; gap:12px; justify-content:flex-end }
.edit { width:100%; justify-content:space-between; padding:18px 0; border:0; border-top:1px solid var(--line); background:none; color:var(--ink); font:inherit }
span,small { color:var(--muted); font:var(--type-meta) }
.edit:hover span { color:var(--accent-deep) }
label { display:grid; gap:8px; margin:14px 0 6px; color:var(--ink-2) }
input,textarea { font:inherit; border-radius:12px; border:1px solid var(--line); background:var(--bg); color:var(--ink); padding:12px; width:100%; resize:vertical }
footer { margin-top:18px }
</style>
