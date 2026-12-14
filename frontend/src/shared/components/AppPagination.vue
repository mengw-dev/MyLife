<script setup lang="ts">
import { ElPagination } from 'element-plus'

const props = defineProps<{
  page: number
  pageSize: number
  pageSizes?: number[]
  total: number
}>()

const emit = defineEmits<{
  (e: 'change', payload: { page: number; pageSize: number }): void
}>()

function onChange(page: number, pageSize: number) {
  emit('change', { page, pageSize })
}
</script>

<template>
  <div v-if="props.total > 0 && (props.total > 10 || props.total > props.pageSize || props.page > 1)" class="app-pagination">
    <nav class="compact-pages" aria-label="分页"><button class="quiet-button" :disabled="page <= 1" @click="onChange(page-1,pageSize)">上一页</button><span>{{ page }} / {{ Math.ceil(total/pageSize) }}</span><button class="quiet-button" :disabled="page * pageSize >= total" @click="onChange(page+1,pageSize)">下一页</button></nav>
    <ElPagination
      background
      layout="prev, pager, next, sizes, total"
      :total="props.total"
      :page-size="props.pageSize"
      :current-page="props.page"
      :page-sizes="props.pageSizes ?? [10, 20, 50, 100]"
      @update:current-page="(p: number) => onChange(p, props.pageSize)"
      @update:page-size="(s: number) => onChange(1, s)"
    />
  </div>
</template>

<style scoped>
.app-pagination {
  display: flex;
  justify-content: center;
  padding: 18px 0 4px;
}
.compact-pages {display:none}.app-pagination{container-type:inline-size}@container(max-width:560px){.compact-pages{display:flex;align-items:center;gap:8px}.el-pagination{display:none}}
</style>
