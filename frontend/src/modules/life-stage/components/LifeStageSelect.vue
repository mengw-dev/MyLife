<script setup lang="ts">
import type { LifeStage } from '@/shared/types/entities'
import { useResource } from '@/shared/composables/useResource'
import { useAuthStore } from '@/stores/auth'
import { lifeStageApi } from '../api/life-stage.api'

withDefaults(defineProps<{ emptyLabel?: string; disabled?: boolean }>(), { emptyLabel: '不关联阶段' })
const emit = defineEmits<{ select: [stage?: LifeStage] }>()
const model = defineModel<string>({ required: true })
const auth = useAuthStore()
const { data, error, loading, retry } = useResource(() => {
  void auth.generation
  return lifeStageApi.list()
})
</script>

<template>
  <div class="stage-select">
    <label>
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
label { display: grid; gap: 6px; font-size: 14px; color: var(--ink-2); }
select {
  width: 100%; min-height: 38px; padding: 6px 9px; border: 1px solid var(--line-strong);
  border-radius: var(--radius); background: var(--bg); color: var(--ink); font: inherit;
}
</style>
