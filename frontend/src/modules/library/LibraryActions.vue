<script setup lang="ts">
import { ElDropdown, ElDropdownItem, ElDropdownMenu } from 'element-plus'
import { useRouter } from 'vue-router'

const props = defineProps<{ date: string; busy: boolean }>()
const emit = defineEmits<{ edit: []; remove: [] }>()
const router = useRouter()
function choose(action: string) {
  if (action === 'month') {
    void router.push({ path: '/timeline/year/' + props.date.slice(0, 4) + '/month/' + Number(props.date.slice(5, 7)) })
  } else if (action === 'remove') emit('remove')
}
</script>
<template>
  <div class="reading-actions">
    <button class="quiet-button" type="button" :disabled="busy" @click="emit('edit')">编辑记录</button>
    <ElDropdown trigger="click" placement="bottom-end" @command="choose">
      <button type="button" class="more" :disabled="busy" aria-label="更多记录操作" title="更多操作">⋯</button>
      <template #dropdown>
        <ElDropdownMenu>
          <ElDropdownItem command="month">查看本月</ElDropdownItem>
          <ElDropdownItem command="remove" class="delete-option">删除</ElDropdownItem>
        </ElDropdownMenu>
      </template>
    </ElDropdown>
  </div>
</template>
<style scoped>
.reading-actions { display:flex; align-items:center; gap:4px; }
.more { min-width:40px; min-height:40px; font:20px/1 var(--font-sans); color:var(--muted); background:none; border:0; cursor:pointer; border-radius:50%; }
.more:hover { background:var(--bg-soft); color:var(--ink); }
.delete-option { color:var(--danger); }
@media(pointer:coarse) { .more { min-width:44px; min-height:44px; } }
</style>
