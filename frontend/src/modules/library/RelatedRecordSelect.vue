<script setup lang="ts">
import { computed, ref, watch } from 'vue'
import { ElOption, ElSelect } from 'element-plus'
import { diaryApi } from '@/modules/diary/api/diary.api'
import { knowledgeApi, type KnowledgeNoteOption } from '@/modules/knowledge/api/knowledge.api'
import { useResource } from '@/shared/composables/useResource'
import { timestampDate } from '@/shared/utils/date'
import { useAuthStore } from '@/stores/auth'
import type { Diary } from '@/shared/types/entities'

const props = defineProps<{ kind: 'note' | 'diary'; disabled?: boolean }>()
const model = defineModel<string>({ required: true })
const auth = useAuthStore()
const label = computed(() => props.kind === 'note' ? '关联知识笔记' : '关联日记')
const keyword = ref('')
const initialId = model.value
const page = ref(1)

function toOption(record: Diary | KnowledgeNoteOption) {
  const date = 'recordDate' in record ? record.recordDate : timestampDate(record.createdAt)
  return { id: record.id, title: `${date} · ${record.title || '无标题'}` }
}

function searchRecords(value: string) {
  const term = value.trim()
  if (term === keyword.value) return
  keyword.value = term
  page.value = 1
}

const { data, error, loading, retry } = useResource(async () => {
  void auth.generation
  const query = { page: page.value, pageSize: 20, keyword: keyword.value || undefined }
  const result = await (props.kind === 'note'
    ? knowledgeApi.listOptions(query)
    : diaryApi.list({ ...query, ownedOnly: true }))
  return { records: result.records.map(toOption), pages: result.pages }
})
const initial = useResource(async () => {
  void auth.generation
  if (!initialId) return undefined
  const record = props.kind === 'note'
    ? (await knowledgeApi.listOptions({ id: initialId, page: 1, pageSize: 1 })).records[0]
    : await diaryApi.get(initialId)
  return record ? toOption(record) : undefined
})
const selected = ref<{ id: string; title: string }>()
const options = computed(() => {
  const records = data.value?.records ?? []
  const previous = selected.value ?? initial.data.value
  if (!model.value || records.some(record => record.id === model.value)) return records
  return [
    previous?.id === model.value ? previous : { id: model.value, title: '原关联记录' },
    ...records,
  ]
})
function turnPage(delta: number) {
  if (loading.value || props.disabled || !data.value) return
  const next = page.value + delta
  if (next > 0 && next <= Math.max(data.value.pages, page.value)) page.value = next
}

function handlePageKey(event: KeyboardEvent) {
  if (!(event.target instanceof HTMLInputElement) || event.target.getAttribute('aria-expanded') !== 'true') return
  if (event.key !== 'PageUp' && event.key !== 'PageDown') return
  if (Math.max(page.value, data.value?.pages ?? 0) < 2) return
  event.preventDefault()
  event.stopPropagation()
  turnPage(event.key === 'PageUp' ? -1 : 1)
}

watch(model, id => {
  selected.value = options.value.find(record => record.id === id && record.title !== '原关联记录')
})
</script>

<template>
  <div class="related-record" @keydown.capture="handlePageKey">
    <span>{{ label }}</span>
    <ElSelect
      v-model="model"
      :aria-label="label"
      :disabled="disabled"
      :loading="loading"
      :remote-method="searchRecords"
      :value-on-clear="() => ''"
      clearable filterable remote
      placeholder="输入标题或正文关键词"
    >
      <ElOption v-for="record in options" :key="record.id" :value="record.id" :label="record.title" />
      <template #footer v-if="data && (data.pages > 1 || page > 1)">
        <div class="related-pages" @mousedown.prevent>
          <button type="button" class="quiet-button" :disabled="page <= 1 || disabled" @click="turnPage(-1)">上一页</button>
          <span aria-live="polite">{{ page }} / {{ Math.max(page, data.pages) }}</span>
          <button type="button" class="quiet-button" :disabled="page >= data.pages || disabled" @click="turnPage(1)">下一页</button>
        </div>
      </template>
    </ElSelect>
    <button v-if="error" type="button" class="quiet-button" :disabled="disabled" @click="retry">重试加载记录</button>
    <button v-if="initial.error.value && model === initialId && !selected" type="button" class="quiet-button"
      :disabled="disabled" @click="initial.retry">重试读取原关联记录</button>
  </div>
</template>

<style scoped>
.related-record { display: grid; gap: 6px; font-size: 14px; color: var(--ink-2); }
.related-pages { display: flex; align-items: center; justify-content: space-between; gap: 6px; font: var(--type-meta); }
</style>
