<script setup lang="ts">
import { computed, ref, watch } from 'vue'
import { ElOption, ElSelect } from 'element-plus'
import { diaryApi } from '@/modules/diary/api/diary.api'
import { knowledgeApi } from '@/modules/knowledge/api/knowledge.api'
import { useResource } from '@/shared/composables/useResource'
import { useAuthStore } from '@/stores/auth'

const props = defineProps<{ kind: 'note' | 'diary'; disabled?: boolean }>()
const model = defineModel<string>({ required: true })
const auth = useAuthStore()
const label = computed(() => props.kind === 'note' ? '关联知识笔记' : '关联日记')
const keyword = ref('')
const initialId = model.value
const { data, error, loading, retry } = useResource(async () => {
  void auth.generation
  const query = { page: 1, pageSize: 20, keyword: keyword.value.trim() || undefined }
  const page = await (props.kind === 'note' ? knowledgeApi.listNotes(query) : diaryApi.list(query))
  return page.records.map(record => ({ id: record.id, title: record.title }))
})
const initial = useResource(async () => {
  void auth.generation
  if (!initialId) return undefined
  const record = await (props.kind === 'note' ? knowledgeApi.getNote(initialId) : diaryApi.get(initialId))
  return { id: record.id, title: record.title }
})
const selected = ref<{ id: string; title: string }>()
const options = computed(() => {
  const records = data.value ?? []
  const previous = selected.value ?? initial.data.value
  if (!model.value || records.some(record => record.id === model.value)) return records
  return [
    previous?.id === model.value ? previous : { id: model.value, title: '原关联记录' },
    ...records,
  ]
})
watch(model, id => {
  selected.value = options.value.find(record => record.id === id && record.title !== '原关联记录')
})
</script>

<template>
  <div class="related-record">
    <span>{{ label }}</span>
    <ElSelect
      v-model="model"
      :aria-label="label"
      :disabled="disabled"
      :loading="loading"
      :remote-method="value => keyword = value"
      :value-on-clear="() => ''"
      clearable filterable remote
      placeholder="输入标题或正文关键词"
    >
      <ElOption v-for="record in options" :key="record.id" :value="record.id" :label="record.title" />
    </ElSelect>
    <button v-if="error" type="button" class="quiet-button" :disabled="disabled" @click="retry">重试加载记录</button>
  </div>
</template>

<style scoped>
.related-record { display: grid; gap: 6px; font-size: 14px; color: var(--ink-2); }
</style>
