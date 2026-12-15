<script setup lang="ts">
import DateField from '@/shared/components/DateField.vue'
const from = defineModel<string>('from', { required: true })
const to = defineModel<string>('to', { required: true })
</script>

<template>
  <div class="date-range">
    <label><span>开始日期</span><DateField v-model="from" label="开始日期" :max="to" /></label>
    <label><span>结束日期</span><DateField v-model="to" label="结束日期" :min="from" /></label>
  </div>
</template>

<style scoped>
.date-range { display: grid; grid-template-columns: repeat(auto-fit, minmax(min(120px, 100%), 1fr)); gap: 8px; }
label { min-width:0; display: grid; gap: 6px; font-size: 14px; color: var(--ink-2); }
</style>
