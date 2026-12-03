<script setup lang="ts">
import { ref } from 'vue'
import { studyApi } from '@/modules/study/api/study.api'
import { eventApi } from '@/modules/event/api/event.api'

const props = defineProps<{ type: 'study' | 'event'; id: string }>()
const emit = defineEmits<{ reviewed: [version: number] }>()
const latest = ref<{ version: number; fields: Record<string, string | null> }>()
const loading = ref(false)
const error = ref('')
async function readLatest() {
  loading.value = true
  error.value = ''
  try {
    if (props.type === 'study') {
      const row = await studyApi.get(props.id)
      latest.value = { version: row.version, fields: { 标题: row.title, 日期: row.studyDate, 学习内容: row.content,
        我的理解: row.understanding, 疑问: row.questions, 关联笔记: row.noteTitleSnapshot ?? row.noteId, 阶段编号: row.stageId } }
    } else {
      const row = await eventApi.get(props.id)
      latest.value = { version: row.version, fields: { 标题: row.title, 日期: row.eventDate, 描述: row.description,
        日记编号: row.diaryId, 阶段编号: row.stageId, 照片编号: row.mediaIds.join('、') } }
    }
  } catch {
    error.value = '读取失败，可以重试。'
  } finally {
    loading.value = false
  }
}
</script>

<template>
  <section aria-label="核对已保存版本">
    <p role="status">请核对当前已保存的记录。你的草稿保留在下方。</p>
    <button v-if="!latest" type="button" class="quiet-button" :disabled="loading" @click="readLatest">查看已保存版本</button>
    <p v-if="error" role="alert">{{ error }}</p>
    <template v-if="latest">
      <dl><template v-for="(value, label) in latest.fields" :key="label"><dt>{{ label }}</dt><dd>{{ value || '无' }}</dd></template></dl>
      <button type="button" class="quiet-button" @click="emit('reviewed', latest.version)">已核对，继续编辑草稿</button>
    </template>
  </section>
</template>

<style scoped>
dd { white-space: pre-wrap; overflow-wrap: anywhere; }
</style>
