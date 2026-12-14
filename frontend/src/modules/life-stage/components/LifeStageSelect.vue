<script setup lang="ts">
import { ref } from 'vue'
import { ElOption, ElSelect } from 'element-plus'
import type { LifeStage } from '@/shared/types/entities'
import { useResource } from '@/shared/composables/useResource'
import { useAuthStore } from '@/stores/auth'
import { lifeStageApi } from '../api/life-stage.api'

withDefaults(defineProps<{ emptyLabel?: string; disabled?: boolean; themed?: boolean }>(), { emptyLabel: '不关联阶段' })
const emit = defineEmits<{ select: [stage?: LifeStage]; open: [] }>()
const model = defineModel<string>({ required: true })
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
  <div class="stage-select">
    <template v-if="themed">
      <label for="stage-scope">人生阶段</label>
      <ElSelect ref="picker" id="stage-scope" v-model="model" aria-label="人生阶段" popper-class="stage-scope-menu"
        :empty-values="[null, undefined]" :disabled="disabled || loading || !!error"
        @visible-change="$event && emit('open')" @change="emit('select', data?.find(stage => stage.id === model))">
        <ElOption value="" :label="emptyLabel" />
        <ElOption v-if="model && !data?.some(stage => stage.id === model)" :value="model"
          :label="loading || error ? '已选阶段' : '原阶段已不可用'" disabled />
        <ElOption v-for="stage in data" :key="stage.id" :value="stage.id" :label="stage.name" />
        <ElOption v-if="!loading && !error && !data?.length" disabled value="none" label="还没有创建人生阶段" />
      </ElSelect>
    </template>
    <label v-else>
      <span>人生阶段</span>
      <select
        v-model="model"
        :disabled="disabled || loading || !!error"
        @change="emit('select', data?.find(stage => stage.id === model))"
      >
        <option value="">{{ emptyLabel }}</option>
        <option v-if="model && !data?.some(stage => stage.id === model)" :value="model">
          {{ loading || error ? '已选阶段' : '原阶段已不可用' }}
        </option>
        <option v-for="stage in data" :key="stage.id" :value="stage.id">{{ stage.name }}</option>
      </select>
    </label>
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
select {
  width: 100%; min-height: 38px; padding: 6px 9px; border: 1px solid var(--line-strong);
  border-radius: var(--radius); background: var(--bg); color: var(--ink); font: inherit;
}
</style>
