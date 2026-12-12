<script setup lang="ts">
import { ref } from 'vue'
import type { Diary } from '@/shared/types/entities'
import WeatherLabel from '@/shared/components/WeatherLabel.vue'
import AppImage from '@/shared/components/AppImage.vue'
import { mediaThumbnailUrl } from '@/shared/utils/media'
import { diaryApi } from '../api/diary.api'

const props = defineProps<{ id: string; draftStageId: string; disabled?: boolean }>()
const emit = defineEmits<{ reviewed: [latest: Diary] }>()
const latest = ref<Diary>()
const loading = ref(false)
const error = ref('')

async function loadSavedVersion() {
  if (props.disabled || loading.value) return
  latest.value = undefined
  error.value = ''
  loading.value = true
  try {
    latest.value = await diaryApi.get(props.id)
  } catch (cause) {
    error.value = cause instanceof Error ? cause.message : '暂时无法读取已保存版本。'
  } finally {
    loading.value = false
  }
}
</script>

<template>
  <section class="version-review" aria-label="日记版本冲突">
    <p role="status">草稿已保留。请先核对已保存版本，再继续编辑。</p>
    <button type="button" class="quiet-button" :disabled="loading || disabled" @click="loadSavedVersion">
      {{ loading ? '正在读取…' : latest ? '重新读取已保存版本' : '查看已保存版本' }}
    </button>
    <p v-if="error" role="alert">{{ error }}</p>
    <template v-if="latest">
      <div class="saved-version" tabindex="0" aria-label="已保存的日记">
        <p class="saved-meta">已保存版本 · {{ latest.recordDate }} <WeatherLabel v-if="latest.weatherCode" :code="latest.weatherCode" /></p>
        <h3>{{ latest.title }}</h3>
        <p class="saved-content">{{ latest.content }}</p>
        <p v-if="(latest.stageId || '') !== draftStageId" class="saved-meta">已保存版本的人生阶段与草稿不同。</p>
        <div v-if="latest.mediaIds.length" class="saved-photos">
          <AppImage v-for="id in latest.mediaIds" :key="id" :src="mediaThumbnailUrl(id)" alt="已保存版本的照片" />
        </div>
      </div>
      <button type="button" class="quiet-button" :disabled="disabled" @click="emit('reviewed', latest)">
        已核对，保留草稿继续编辑
      </button>
    </template>
  </section>
</template>

<style scoped>
.version-review { display: grid; justify-items: start; gap: 8px; margin-bottom: 14px; padding: 12px; border: 1px solid var(--line-strong); border-radius: var(--radius); color: var(--ink); background: var(--bg-soft); }
.version-review p, h3 { margin: 0; }
.saved-version { width: 100%; max-height: 34dvh; overflow: auto; padding: 10px; border-radius: var(--radius); background: var(--surface); overflow-wrap: anywhere; }
.saved-meta { color: var(--muted); font: var(--type-meta); }
.saved-content { white-space: pre-wrap; font: var(--type-reading); padding-block: 6px; }
.saved-photos { display: grid; grid-template-columns: repeat(auto-fill, minmax(min(72px, 100%), 1fr)); gap: 6px; }
</style>
