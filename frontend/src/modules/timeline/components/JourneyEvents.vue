<script setup lang="ts">
import { Flag } from '@element-plus/icons-vue'
import { ref, watch } from 'vue'
import AppDialog from '@/shared/components/AppDialog.vue'
import ResourceState from '@/shared/components/ResourceState.vue'
import EntrySummary from './EntrySummary.vue'
import TimelinePager from './TimelinePager.vue'
import { useTimeline } from '../composables/useTimeline'
const props = defineProps<{ year: number; visible: boolean }>()
defineEmits<{ close: [] }>()
const page = ref(1), timeline = useTimeline()
watch(() => props.year, () => { page.value = 1 })
const { data, loading, error, retry } = timeline.load(() => timeline.year(props.year, page.value))
</script>
<template>
  <AppDialog :icon="Flag" :visible="visible" :title="year + ' 年的重要时刻'" @close="$emit('close')">
    <ResourceState :loading="loading" :error="error" @retry="retry">
      <template v-if="data"><p v-if="!data.eventPagination.total">这一年还没有匹配的重要事件。</p><EntrySummary v-for="entry in data.events" :key="entry.id" :entry="entry" show-date /><TimelinePager :page="data.eventPagination" label="年度事件分页" @change="page = $event" /></template>
    </ResourceState>
  </AppDialog>
</template>
