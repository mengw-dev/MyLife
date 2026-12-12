<script setup lang="ts">
const from = defineModel<string>('from', { required: true })
const to = defineModel<string>('to', { required: true })
</script>

<template>
  <div class="date-range">
    <label><span>开始日期</span><input v-model="from" type="date" min="1000-01-01" :max="to || '9999-12-31'"></label>
    <label><span>结束日期</span><input v-model="to" type="date" :min="from || '1000-01-01'" max="9999-12-31"></label>
  </div>
</template>

<style scoped>
.date-range { display: grid; grid-template-columns: repeat(auto-fit, minmax(min(120px, 100%), 1fr)); gap: 8px; }
label { min-width:0; display: grid; gap: 6px; font-size: 14px; color: var(--ink-2); }
input {
  min-width:0; width: 100%; min-height: 44px; padding: 6px 9px; border: 1px solid var(--line-strong);
  border-radius: var(--radius); background: var(--bg); color: var(--ink); font: inherit;
}
</style>
