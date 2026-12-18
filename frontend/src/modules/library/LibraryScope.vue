<script setup lang="ts">
import { computed, ref } from 'vue'
import { Calendar } from '@element-plus/icons-vue'
import AppDialog from '@/shared/components/AppDialog.vue'
import { validDateKey } from '@/shared/utils/date'
import SearchDateRange from '@/modules/search/components/SearchDateRange.vue'
import LifeStageSelect from '@/modules/life-stage/components/LifeStageSelect.vue'
import type { SearchScope } from '@/modules/search/scope'

const props = defineProps<{ scope?: SearchScope }>()
const emit = defineEmits<{ apply: [scope: SearchScope] }>()
const open = ref(false)
const from = ref('')
const to = ref('')
const stageId = ref('')
const dates = ref<InstanceType<typeof SearchDateRange>>()
const stagePicker = ref<InstanceType<typeof LifeStageSelect>>()
const invalid = computed(() => (from.value && !validDateKey(from.value))
  || (to.value && !validDateKey(to.value)) || (from.value && to.value && from.value > to.value))
function show() {
  from.value = props.scope?.from ?? ''
  to.value = props.scope?.to ?? ''
  stageId.value = props.scope?.stageId ?? ''
  open.value = true
}
function apply(clear = false) {
  if (!clear && invalid.value) return
  open.value = false
  emit('apply', clear ? {} : { from: from.value || undefined, to: to.value || undefined, stageId: stageId.value || undefined })
}
</script>

<template>
  <button type="button" class="scope-trigger" aria-label="日期与阶段" aria-haspopup="dialog" :class="{ active: scope }" @click="show">
    <template v-if="scope">已筛选</template>
    <template v-else><span class="full-label">日期与阶段</span><span class="short-label">筛选</span></template>
  </button>
  <AppDialog :visible="open" :icon="Calendar" title="日期与阶段" width="480px" @close="open = false">
    <form v-if="open" id="library-scope" @submit.prevent="apply()">
      <SearchDateRange ref="dates" v-model:from="from" v-model:to="to" @collapsed="stagePicker?.reposition()" />
      <LifeStageSelect ref="stagePicker" v-model="stageId" empty-label="全部阶段" @open="dates?.close()" />
      <p v-if="invalid" role="alert">请输入有效的日期范围，开始日期不能晚于结束日期。</p>
    </form>
    <template #footer>
      <button type="button" class="quiet-button" @click="apply(true)">清除筛选</button>
      <button class="primary-link" type="submit" form="library-scope">应用筛选</button>
    </template>
  </AppDialog>
</template>

<style scoped>
.short-label { display:none; }
@container (max-width:289px) {
  .full-label { display:none; }
  .short-label { display:inline; }
}
#library-scope { display:grid; gap:18px; padding:4px; }
.scope-trigger {
  border:0; border-radius:8px; background:transparent; color:var(--accent-deep);
  padding:6px; min-height:36px; font:inherit; white-space:nowrap; cursor:pointer;
}
@media (pointer:coarse) { .scope-trigger { min-height:44px; } }
.scope-trigger:is(:hover,.active) { color:var(--accent-deep); background:color-mix(in srgb,var(--accent) 12%,transparent); }
[role=alert] { color:var(--warning); }
</style>
