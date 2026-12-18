<script setup lang="ts">
import { bookPage } from '@/modules/library/catalog'
import { useRouter } from 'vue-router'
import AppDialog from '@/shared/components/AppDialog.vue'
import RecordKind from '@/shared/components/RecordKind.vue'
import ResourceState from '@/shared/components/ResourceState.vue'
import { useBookmarks } from '../reading'
import type { Bookmark } from '../api/yearbook.api'

const props = defineProps<{ catalog: boolean }>()
const emit = defineEmits<{ close: [] }>()
const router = useRouter()
const { data, loading, error, retry } = useBookmarks()
async function read(row: Bookmark) {
  if (props.catalog) {
    const target = bookPage(row, row.date, router.currentRoute.value.fullPath, true)
    if (!await router.push(target)) emit('close')
    return
  }
  const query = { view: 'split', item: row.type + '-' + row.id, focusDate: row.date }
  if (router.currentRoute.value.query.item === query.item && router.currentRoute.value.name === 'library') {
    emit('close')
    return
  }
  if (!await router.push({ name: 'library', query })) emit('close')
}
</script>

<template>
  <AppDialog visible title="我的折页" width="480px" @close="emit('close')">
    <ResourceState :loading="loading" :error="error" @retry="retry">
      <p v-if="!data?.length">读到想再看一遍的记录，点一下右上角的折角，就能在这里找到它。</p>
      <button v-for="row in data" :key="row.type + row.id" class="fold reading-row" @click="read(row)">
        <RecordKind :type="row.type" /><time>{{ row.date }}</time>
        <strong>{{ row.title || '未命名记录' }}</strong>
      </button>
    </ResourceState>
  </AppDialog>
</template>

<style scoped>
.fold {
  display:block; width:100%; padding:13px; text-align:left; border:0;
  color:var(--ink); font:var(--type-meta);
}
.fold + .fold::before {
  content:''; display:block; height:1px; margin:-17px 0 16px; background:var(--line);
}
.fold + .fold { margin-top:8px; }
time { float:right; color:var(--muted) }
strong { display:block; margin-top:6px; font:600 18px var(--font-serif); overflow-wrap:anywhere }
p { line-height:1.9; color:var(--ink-2) }
</style>
