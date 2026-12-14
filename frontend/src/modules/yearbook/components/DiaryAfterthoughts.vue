<script setup lang="ts">
import { nextTick, ref } from 'vue'
import { ElMessageBox } from 'element-plus'
import { useAuthStore } from '@/stores/auth'
import { useResource } from '@/shared/composables/useResource'
import { useUnsavedGuard } from '@/shared/composables/useUnsavedGuard'
import { todayKey } from '@/shared/utils/date'
import { yearbookApi } from '../api/yearbook.api'
import { elapsedDays } from '../reading'

const props = defineProps<{ id: string; date: string; disabled?: boolean }>()
const auth = useAuthStore()
const { data, loading, error, retry } = useResource(() => {
  void auth.generation
  return yearbookApi.afterthoughts(props.id)
})
const text = ref(''), problem = ref('')
const field = ref<HTMLTextAreaElement>()
const editing = ref(false), busy = ref(false)
let attempt: { key: string; content: string } | undefined
const confirmDiscard = useUnsavedGuard(() => busy.value || !!text.value.trim())
defineExpose({ editing, busy })
async function begin() {
  editing.value = true
  await nextTick()
  field.value?.focus()
}
function resetEditor() {
  text.value = problem.value = ''
  editing.value = false
  attempt = undefined
}
async function cancel() {
  if (!busy.value && await confirmDiscard()) resetEditor()
}
async function save() {
  const content = text.value.trim()
  if (busy.value || !content) return
  const generation = auth.generation
  busy.value = true
  problem.value = ''
  try {
    if (attempt?.content !== content) attempt = { key: crypto.randomUUID(), content }
    const result = await yearbookApi.append(props.id, attempt.key, content)
    if (generation !== auth.generation) return
    data.value = result
    resetEditor()
  } catch (cause) {
    problem.value = cause instanceof Error ? cause.message : '未能保存，请重试'
  } finally { busy.value = false }
}
async function remove(id: string) {
  const generation = auth.generation
  try {
    await ElMessageBox.confirm('只删除这段补写，原文会保留。删除后无法恢复。', '删除这段后来？',
      { confirmButtonText: '删除', cancelButtonText: '取消' })
  } catch { return }
  if (busy.value || generation !== auth.generation) return
  busy.value = true
  problem.value = ''
  try {
    await yearbookApi.remove(props.id, id)
    if (generation === auth.generation) data.value = data.value?.filter(row => row.id !== id)
  } catch (cause) {
    problem.value = cause instanceof Error ? cause.message : '未能删除，请重试'
  } finally { busy.value = false }
}
</script>

<template>
  <section v-if="!loading && (date <= todayKey() || data?.length || error)" class="afterthoughts" aria-label="后来">
    <button v-if="error" class="quiet-button" @click="retry">重新读取后来</button>
    <article v-for="note in data" :key="note.id">
      <header>
        <strong>后来</strong><time>{{ note.writtenOn }}</time>
        <span v-if="elapsedDays(date, note.writtenOn)">相隔 {{ elapsedDays(date, note.writtenOn) }} 天</span>
        <button v-if="!editing" class="quiet-button" :disabled="busy || disabled" @click="remove(note.id)">删除</button>
      </header>
      <p>{{ note.content }}</p>
    </article>
    <p v-if="problem" role="alert">{{ problem }}</p>
    <form v-if="editing" @submit.prevent="save">
      <textarea ref="field" v-model="text" aria-label="后来" rows="4" maxlength="2000" required
        :disabled="busy" placeholder="现在回头看，你想对那时的自己说什么？" />
      <footer><button class="quiet-button" type="button" :disabled="busy" @click="cancel">取消</button>
        <button class="primary-link" :disabled="busy || !text.trim()">保存后来</button></footer>
    </form>
    <button v-else-if="data && date <= todayKey()" class="quiet-button write" :disabled="busy || disabled" @click="begin">＋ 写下「后来」</button>
  </section>
</template>

<style scoped>
.afterthoughts { margin-top:24px; padding-top:14px; border-top:1px solid var(--line); color:var(--ink-2) }
article { margin:4px 0 18px; padding-left:16px; border-left:2px solid var(--warm) }
header,footer { display:flex; align-items:center; gap:10px; flex-wrap:wrap; font:var(--type-meta); color:var(--muted) }
header strong { font:600 18px var(--font-serif); color:var(--warm) }
header button { margin-left:auto; color:var(--muted) }
p { margin:6px 0; white-space:pre-wrap; overflow-wrap:anywhere; font:var(--type-reading) }
textarea { width:100%; background:var(--bg); color:var(--ink); border:1px solid var(--line-strong); border-radius:12px; padding:14px; font:var(--type-reading); resize:vertical }
footer { justify-content:flex-end; margin-top:10px }
.write { color:var(--accent-deep) }
</style>
