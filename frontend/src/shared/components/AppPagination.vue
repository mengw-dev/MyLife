<script setup lang="ts">
import { ElOption, ElPagination, ElSelect } from 'element-plus'

const props = defineProps<{
  page: number
  pageSize: number
  pageSizes?: number[]
  reading?: boolean
  batch?: boolean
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
  <div v-if="props.total > 0 && (props.total > 10 || props.total > props.pageSize || props.page > 1)" class="app-pagination" :class="{ reading }">
    <nav class="compact-pages" :aria-label="batch ? '结果批次' : '分页'"><button type="button" class="quiet-button" :disabled="page <= 1" @click="onChange(page-1,pageSize)">{{ batch ? '上一批' : '上一页' }}</button><span>{{ batch ? '批次 ' : '' }}{{ page }} / {{ Math.ceil(total/pageSize) }}</span><button type="button" class="quiet-button" :disabled="page * pageSize >= total" @click="onChange(page+1,pageSize)">{{ batch ? '下一批' : '下一页' }}</button></nav>
    <ElPagination
      popper-class="page-size-menu"
      :prev-text="batch ? '上一批' : undefined"
      :next-text="batch ? '下一批' : undefined"
      :layout="batch ? 'prev, pager, next' : reading ? 'prev, pager, next, sizes' : 'prev, pager, next, sizes, total'"
      :pager-count="reading ? 5 : 7"
      :total="props.total"
      :page-size="props.pageSize"
      :current-page="props.page"
      :page-sizes="props.pageSizes ?? [10, 20, 50, 100]"
      @update:current-page="(p: number) => onChange(p, props.pageSize)"
      @update:page-size="(s: number) => onChange(1, s)"
    />
    <ElSelect v-if="batch" class="batch-size" aria-label="每批结果数" :model-value="pageSize"
      popper-class="page-size-menu" @change="onChange(1, $event)">
      <ElOption v-for="size in pageSizes ?? [10, 20, 50, 100]" :key="size" :value="size" :label="size + ' 条/批'" />
    </ElSelect>
  </div>
</template>

<style scoped>
.app-pagination {
  display: flex;
  justify-content: center;
  padding: 18px 0 4px;
}
.app-pagination :deep(.el-pagination) {
  --el-pagination-bg-color:transparent;
  --el-pagination-button-bg-color:transparent;
  --el-pagination-button-disabled-bg-color:transparent;
  --el-pagination-button-color:var(--ink-2);
  --el-pagination-text-color:var(--ink-2);
  --el-pagination-hover-color:var(--accent-deep);
}
.app-pagination :deep(.el-pagination :is(.btn-prev,.btn-next,.el-pager li)) {
  border-radius:10px; margin-inline:2px;
  transition:background-color .17s var(--ease),color .17s var(--ease);
}
.app-pagination :deep(.el-pagination :is(.btn-prev,.btn-next,.el-pager li):not(:disabled):hover) {
  background:color-mix(in srgb,var(--accent) 8%,transparent);
}
.app-pagination :deep(.el-pagination .el-pager li.is-active) {
  color:var(--accent-deep); background:color-mix(in srgb,var(--accent) 16%,transparent);
}
:global(.el-popper.page-size-menu .el-select-dropdown__item.is-hovering) {
  background:color-mix(in srgb,var(--accent) 7%,var(--surface));
}
:global(.el-popper.page-size-menu .el-select-dropdown__item.is-selected) {
  background:color-mix(in srgb,var(--accent) 14%,var(--surface)); color:var(--accent-deep);
}
.reading { padding-top:10px; align-items:center; gap:14px; }
.batch-size { width:112px; }
.batch-size :deep(.el-select__wrapper) { border-radius:10px; background:var(--surface); }
@container(max-width:560px) { .batch-size { display:none; } }
.reading :deep(.el-pagination .el-pager li.is-active) { background:none; color:var(--accent-deep); text-decoration:underline; text-underline-offset:6px; }
.compact-pages {display:none}.app-pagination{container-type:inline-size}@container(max-width:560px){.compact-pages{display:flex;align-items:center;gap:8px}.el-pagination{display:none}}
</style>
