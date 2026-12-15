<script setup lang="ts">
import { computed, ref, watch } from 'vue'
import type { YearHighlight } from '@/shared/types/entities'
import ResourceState from '@/shared/components/ResourceState.vue'
import AppImage from '@/shared/components/AppImage.vue'
import { mediaThumbnailUrl } from '@/shared/utils/media'
import { fetchYearHighlightCandidates } from '../../api/yearProfile.api'

const props = defineProps<{ year: number; disabled: boolean }>()
const selected = defineModel<YearHighlight[]>({ required: true })
const labels = { diary: '日记', event: '事件', photo: '照片' }
const type = ref<YearHighlight['type']>('diary')
const open = ref(false)
const page = ref(1)
const pageSize = 12
const rows = ref<YearHighlight[]>([])
const total = ref(0)
const loading = ref(false)
const error = ref<string>()
let requestId = 0
const selection = computed(() => new Set(selected.value.map(item => `${item.type}:${item.id}`)))
const canAdd = computed(() => selected.value.length < 20)

async function load() {
  const id = ++requestId
  loading.value = true
  error.value = undefined
  try {
    const result = await fetchYearHighlightCandidates(props.year, type.value, page.value, pageSize)
    if (id !== requestId) return
    rows.value = result.records
    total.value = result.total
  } catch (cause) {
    if (id === requestId) error.value = cause instanceof Error ? cause.message : '暂时无法读取可选记录。'
  } finally {
    if (id === requestId) loading.value = false
  }
}

function pickType(next: YearHighlight['type']) {
  type.value = next
  page.value = 1
  void load()
}

function choosePage(next: number) {
  page.value = next
  void load()
}

function add(item: YearHighlight) {
  if (canAdd.value && !selection.value.has(`${item.type}:${item.id}`)) selected.value = [...selected.value, item]
}

function reorder(index: number, target: number) {
  const next = [...selected.value]
  const [item] = next.splice(index, 1)
  if (!item) return
  next.splice(target, 0, item)
  selected.value = next
}

watch(() => props.year, () => { if (open.value) pickType(type.value) })
</script>

<template>
  <section class="highlight-editor" aria-label="年度精选">
    <div class="picker-heading">
      <h2>年度精选 · 已选 {{ selected.length }} 项</h2>
    <button type="button" class="quiet-button" :aria-expanded="open" :disabled="disabled" @click="open = !open; if (open) load()">
      {{ open ? '收起可选记录' : '挑选片段' }}
    </button>
    </div>
    <div v-show="open">
    <ol v-if="selected.length" class="selected-highlights">
      <li v-for="(item, index) in selected" :key="`${item.type}:${item.id}`">
        <span>{{ item.title || labels[item.type] }}</span>
        <button type="button" class="quiet-button" :disabled="disabled || index === 0" @click="reorder(index, index - 1)">上移</button>
        <button type="button" class="quiet-button" :disabled="disabled || index === selected.length - 1" @click="reorder(index, index + 1)">下移</button>
        <button type="button" class="quiet-button" :disabled="disabled" @click="selected = selected.filter((_, position) => position !== index)">移除</button>
      </li>
    </ol>
    <p v-else>从当年日记、事件或全相册中挑选。</p>
    <p v-if="!canAdd" role="status">已选满 20 项。</p>

    </div>
    <div v-if="open" class="highlight-picker">
      <div class="picker-actions" aria-label="可选记录类型">
        <button v-for="(label, key) in labels" :key="key" type="button" class="quiet-button" :aria-pressed="type === key"
          :title="key === 'photo' ? '全部相册照片（含未标日期）' : year + ' 年的' + label"
          :disabled="disabled" @click="pickType(key)">{{ label }}</button>
      </div>
      <ResourceState :loading="loading" :error="error" @retry="load">
        <p v-if="!rows.length">这一页没有可选记录。</p>
        <ul v-else class="candidate-highlights">
          <li v-for="item in rows" :key="item.id">
            <AppImage v-if="item.type === 'photo'" class="candidate-photo" :src="mediaThumbnailUrl(item.id)" alt="" />
            <span>{{ item.title || labels[item.type] }}</span>
            <button type="button" class="quiet-button" :disabled="disabled || !canAdd || selection.has(`${item.type}:${item.id}`)"
              @click="add(item)">{{ selection.has(`${item.type}:${item.id}`) ? '已选' : '添加' }}</button>
          </li>
        </ul>
        <div v-if="total > pageSize" class="picker-actions">
          <button type="button" class="quiet-button" :disabled="disabled || page === 1" @click="choosePage(page - 1)">上一页</button>
          <span>{{ page }} / {{ Math.ceil(total / pageSize) }}</span>
          <button type="button" class="quiet-button" :disabled="disabled || page * pageSize >= total" @click="choosePage(page + 1)">下一页</button>
        </div>
      </ResourceState>
    </div>
  </section>
</template>

<style scoped>
.highlight-editor { padding-top:12px; border-top:1px solid var(--line); }
.picker-heading { display:flex; justify-content:space-between; gap:6px; align-items:center; flex-wrap:wrap; }
.selected-highlights, .candidate-highlights { max-height:clamp(144px,24dvh,240px); overflow:auto; overscroll-behavior:contain; }
.selected-highlights li { display:flex; align-items:center; flex-wrap:wrap; gap:6px; }
.highlight-editor li span { flex:1; min-width:70px; }
.highlight-editor .quiet-button { min-height:44px; padding-inline:9px; }
.highlight-editor .picker-actions [aria-pressed=true] { background:var(--accent-soft); }
@media(max-width:500px) { .selected-highlights li span { flex-basis:100%; } }
.highlight-editor h2 { margin-bottom: 8px; font-size: 1rem; }
.highlight-picker { margin-top: 12px; padding: 12px; border: 1px solid var(--line); border-radius: 12px; }
.picker-actions { display: flex; flex-wrap: wrap; align-items: center; gap: 8px; }
.picker-actions [aria-pressed='true'] { color: var(--accent-deep); }
.selected-highlights { padding-inline-start: 1.25rem; }
.candidate-highlights { padding: 0; list-style: none; }
.candidate-highlights li, .selected-highlights li { margin-block: 8px; }
.candidate-highlights li { display: flex; flex-wrap: wrap; align-items: center; gap: 8px; }
.candidate-highlights span, .selected-highlights span { overflow-wrap: anywhere; }
.candidate-photo { width: 52px; aspect-ratio: 1; border-radius: 6px; object-fit: cover; }
</style>
