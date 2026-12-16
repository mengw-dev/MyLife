<script setup lang="ts">
import { onMounted, ref, useId } from 'vue'
import { ElOption, ElSelect } from 'element-plus'
import type { LifeStage } from '@/shared/types/entities'
import { useResource } from '@/shared/composables/useResource'
import { useAuthStore } from '@/stores/auth'
import { lifeStageApi } from '../api/life-stage.api'

withDefaults(defineProps<{ emptyLabel?: string; disabled?: boolean }>(), { emptyLabel: '不关联阶段' })
const emit = defineEmits<{ select: [stage?: LifeStage]; open: [] }>()
const model = defineModel<string>({ required: true })
const fieldId = useId()
const root = ref<HTMLElement>()
const menuHost = ref<HTMLElement>()
onMounted(() => {
  menuHost.value = root.value?.closest<HTMLElement>('.popover-panel, .el-dialog') ?? document.body
})
const picker = ref<InstanceType<typeof ElSelect>>()
// 内嵌日历收起后，弹窗高度和下拉框锚点会同时变化。
function reposition() { picker.value?.tooltipRef?.updatePopper() }
defineExpose({ reposition })
const auth = useAuthStore()
const { data, error, loading, retry } = useResource(() => {
  void auth.generation
  return lifeStageApi.list()
})
</script>

<template>
  <div ref="root" class="stage-select">
    <label :for="fieldId">人生阶段</label>
    <ElSelect ref="picker" :id="fieldId" :append-to="menuHost" :show-arrow="false" v-model="model" aria-label="人生阶段" popper-class="stage-scope-menu"
      :empty-values="[null, undefined]" :disabled="disabled || loading || !!error"
      @visible-change="$event && emit('open')" @change="emit('select', data?.find(stage => stage.id === model))">
      <ElOption value="" :label="emptyLabel" />
      <ElOption v-if="model && !data?.some(stage => stage.id === model)" :value="model"
        :label="loading || error ? '已选阶段' : '原阶段已不可用'" disabled />
      <ElOption v-for="stage in data" :key="stage.id" :value="stage.id" :label="stage.name" />
      <ElOption v-if="!loading && !error && !data?.length" disabled value="none" label="还没有创建人生阶段" />
    </ElSelect>
    <button v-if="error" type="button" class="quiet-button" :disabled="disabled" @click="retry">重试加载阶段</button>
  </div>
</template>

<style scoped>
.stage-select { min-width: 0; }
.stage-select > .el-select { margin-top:6px; }
:global(.el-popper.stage-scope-menu) { background:var(--surface); border-color:var(--line); border-radius:14px; }
:global(.stage-scope-menu .el-select-dropdown__wrap) { max-height:min(240px,32dvh); }
:global(.stage-scope-menu .el-select-dropdown__item) { height:42px; line-height:42px; padding-right:36px; }
:global(.stage-scope-menu .el-select-dropdown__item.is-hovering) {
  background:color-mix(in srgb,var(--accent) 6%,var(--surface));
}
:global(.stage-scope-menu .el-select-dropdown__item.is-selected) {
  background:color-mix(in srgb,var(--accent) 12%,var(--surface)); color:var(--accent-deep);
}
:global(.stage-scope-menu .el-select-dropdown__item.is-selected::after) {
  content:'✓'; position:absolute; right:14px; color:var(--accent-deep);
}
label { display: grid; gap: 6px; font-size: 14px; color: var(--ink-2); }
.stage-select :deep(.el-select__wrapper) {
  background:var(--bg); color:var(--ink); min-height:40px; border-radius:var(--radius);
  box-shadow:inset 0 0 0 1px var(--line-strong);
}
.stage-select :deep(.el-select__wrapper.is-focused) { box-shadow:inset 0 0 0 1px var(--accent); }
.stage-select :deep(.el-select__selected-item) { color:var(--ink); }
:global(.stage-scope-menu .el-select-dropdown__item) { color:var(--ink-2); margin-inline:5px; border-radius:9px; }
:global(.stage-scope-menu .el-select-dropdown__item.is-disabled) { color:var(--muted); }
@media(pointer:coarse) {
  .stage-select :deep(.el-select__wrapper), :global(.stage-scope-menu .el-select-dropdown__item) { min-height:44px; }
}
</style>
