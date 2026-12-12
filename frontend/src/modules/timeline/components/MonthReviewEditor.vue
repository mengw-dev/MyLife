<script setup lang="ts">
import EditorTimelinePreview from '@/modules/timeline/components/EditorTimelinePreview.vue'
import { computed, ref } from 'vue'
import ReviewCoverPicker from './ReviewCoverPicker.vue'
import AppImage from '@/shared/components/AppImage.vue'
import { mediaThumbnailUrl } from '@/shared/utils/media'
import { fetchMonthProfile, isReviewVersionConflict, saveMonthProfile } from '../api/timeline.api'
import type { MonthProfile } from '../types/timeline'

const props = defineProps<{ profile: MonthProfile; cancellable?: boolean }>()
const emit = defineEmits<{ saved: [profile: MonthProfile]; cancel: [] }>()
const title = ref(props.profile.title ?? '')
const summary = ref(props.profile.summary ?? '')
const cover = ref<string[]>(props.profile.coverMediaId ? [props.profile.coverMediaId] : [])
const saving = ref(false)
const uploading = ref(false)
const error = ref('')
const needsReview = ref(false)
const latest = ref<MonthProfile>()
const expectedVersion = ref(props.profile.version ?? 0)
const busy = computed(() => saving.value || uploading.value)
const dirty = computed(() => title.value !== (props.profile.title ?? '') || summary.value !== (props.profile.summary ?? '')
  || (cover.value[0] ?? null) !== props.profile.coverMediaId)
defineExpose({ busy, dirty })

async function saveReview() {
  if (busy.value || !dirty.value || needsReview.value) return
  saving.value = true
  error.value = ''
  try {
    const saved = await saveMonthProfile(props.profile.year, props.profile.month, {
      title: title.value.trim() || null,
      summary: summary.value.trim() || null,
      coverMediaId: cover.value[0] ?? null,
      expectedVersion: expectedVersion.value,
    })
    title.value = saved.title ?? ''
    summary.value = saved.summary ?? ''
    cover.value = saved.coverMediaId ? [saved.coverMediaId] : []
    emit('saved', saved)
  } catch (cause) {
    error.value = cause instanceof Error ? cause.message : '月度回顾保存失败，请重试。'
    needsReview.value = isReviewVersionConflict(cause)
    if (needsReview.value) await readLatest()
  } finally {
    saving.value = false
  }
}

async function readLatest() {
  try {
    latest.value = await fetchMonthProfile(props.profile.year, props.profile.month)
  } catch {
    error.value = '暂时无法读取最新月度回顾，当前输入仍保留。'
  }
}

function acceptLatestVersion() {
  if (!latest.value) return
  expectedVersion.value = latest.value.version ?? 0
  latest.value = undefined
  needsReview.value = false
  error.value = ''
}
</script>

<template>
  <form class="month-editor" @submit.prevent="saveReview">
    <EditorTimelinePreview :edit="{
      level: 'month', date: profile.year + '-' + String(profile.month).padStart(2, '0') + '-01',
      title, content: summary, coverMediaId: cover[0], dirty,
    }" />
    <div class="review-fields" :class="{ 'has-cover': cover.length > 0 }">
      <label>月度标题
        <input v-model="title" maxlength="120" :disabled="saving" placeholder="用一句话概括这个月">
      </label>
      <label>回顾正文
        <textarea v-model="summary" maxlength="10000" rows="5" :disabled="saving" placeholder="这个月，有哪些事想留下？"></textarea>
      </label>
      <fieldset class="cover-panel">
        <legend>月度封面（可选）</legend>
        <ReviewCoverPicker v-model="cover" :disabled="busy" @uploading="uploading = $event" />
      </fieldset>
    </div>
    <p v-if="error" class="save-error" role="alert">{{ error }}</p>
    <section v-if="needsReview" class="review-conflict">
      <template v-if="latest">
        <h3>最新保存的月度回顾</h3>
        <strong>{{ latest.title }}</strong>
        <p>{{ latest.summary }}</p>
        <AppImage v-if="latest.coverMediaId" class="conflict-cover" :src="mediaThumbnailUrl(latest.coverMediaId)" alt="最新月度封面" />
        <button type="button" class="quiet-button" @click="acceptLatestVersion">已核对，保留我的编辑</button>
      </template>
      <button v-else class="quiet-button" type="button" @click="readLatest">重新读取最新回顾</button>
    </section>
    <footer>
      <slot name="status" />
      <button v-if="cancellable" type="button" class="quiet-button" :disabled="busy" @click="emit('cancel')">取消</button>
      <button type="submit" class="primary-link" :disabled="busy || !dirty || needsReview">{{ busy ? '处理中…' : '保存回顾' }}</button>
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
footer :slotted([role=status]) { margin-right:auto; }
footer { display: flex; justify-content: flex-end; align-items: center; gap: 8px; flex-wrap: wrap; padding-top: 12px; border-top: 1px solid var(--line); }
.save-error { color: var(--danger); margin: 0; }
.review-conflict p { max-height:160px; overflow:auto; white-space:pre-wrap; overflow-wrap:anywhere; }
.conflict-cover { width:105px; margin-block:8px; }
</style>
