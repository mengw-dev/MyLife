<script setup lang="ts">
import { ref } from 'vue'

interface SavedVersion {
  version: number
  fields: Record<string, string | null>
}

const props = defineProps<{ id: string; load: (id: string) => Promise<SavedVersion> }>()
const emit = defineEmits<{ reviewed: [version: number] }>()
const latest = ref<SavedVersion>()
const loading = ref(false)
const error = ref('')
async function readLatest() {
  loading.value = true
  error.value = ''
  try {
    latest.value = await props.load(props.id)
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
