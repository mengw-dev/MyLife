<script setup lang="ts">
import { computed, ref } from 'vue'
import MonthCoverPicker from './MonthCoverPicker.vue'
import { saveMonthProfile } from '../api/timeline.api'
import type { MonthProfile } from '../types/timeline'

const props = defineProps<{ profile: MonthProfile; cancellable?: boolean }>()
const emit = defineEmits<{ saved: [profile: MonthProfile]; cancel: [] }>()
const title = ref(props.profile.title ?? '')
const summary = ref(props.profile.summary ?? '')
const cover = ref<string[]>(props.profile.coverMediaId ? [props.profile.coverMediaId] : [])
const saving = ref(false)
const uploading = ref(false)
const error = ref('')
const busy = computed(() => saving.value || uploading.value)
const dirty = computed(() => title.value !== (props.profile.title ?? '') || summary.value !== (props.profile.summary ?? '')
  || (cover.value[0] ?? null) !== props.profile.coverMediaId)
defineExpose({ busy, dirty })

async function saveReview() {
  if (busy.value) return
  saving.value = true
  error.value = ''
  try {
    const saved = await saveMonthProfile(props.profile.year, props.profile.month, {
      title: title.value.trim() || null,
      summary: summary.value.trim() || null,
      coverMediaId: cover.value[0] ?? null,
    })
    title.value = saved.title ?? ''
    summary.value = saved.summary ?? ''
    cover.value = saved.coverMediaId ? [saved.coverMediaId] : []
    emit('saved', saved)
  } catch (cause) {
    error.value = cause instanceof Error ? cause.message : '月度回顾保存失败，请重试。'
  } finally {
    saving.value = false
  }
}
</script>

<template>
  <form class="month-editor" @submit.prevent="saveReview">
    <label>月度标题
      <input v-model="title" maxlength="120" :disabled="saving" placeholder="用一句话概括这个月">
    </label>
    <label>回顾正文
      <textarea v-model="summary" maxlength="10000" rows="5" :disabled="saving" placeholder="这个月，有哪些事想留下？"></textarea>
    </label>
    <fieldset>
      <legend>月度封面（可选）</legend>
      <MonthCoverPicker v-model="cover" :disabled="busy" @uploading="uploading = $event" />
    </fieldset>
    <p v-if="error" class="save-error" role="alert">{{ error }}</p>
    <footer>
      <button type="submit" class="primary-link" :disabled="busy || !dirty">{{ busy ? '处理中…' : '保存回顾' }}</button>
      <button v-if="cancellable" type="button" class="quiet-button" :disabled="busy" @click="emit('cancel')">取消</button>
      <slot name="status" />
    </footer>
  </form>
</template>

<style scoped>
.month-editor { display: grid; gap: 16px; }
label { display: grid; gap: 7px; color: var(--ink); font: 500 14px/1.5 var(--font-sans); }
input, textarea { width: 100%; box-sizing: border-box; padding: 9px 12px; border: 1px solid var(--line-strong); border-radius: 8px; color: var(--ink); background: var(--surface); font: var(--type-reading); }
textarea { min-height: 7em; resize: vertical; }
fieldset { padding: 0; margin: 0; border: 0; min-width: 0; }
legend { margin-bottom: 8px; font: 500 14px/1.5 var(--font-sans); }
footer { display: flex; align-items: center; gap: 8px; flex-wrap: wrap; padding-top: 12px; border-top: 1px solid var(--line); }
.save-error { color: var(--danger); margin: 0; }
</style>
