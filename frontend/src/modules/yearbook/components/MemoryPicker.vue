<script setup lang="ts">
import { watch } from 'vue'
import { useAuthStore } from '@/stores/auth'
import AppDialog from '@/shared/components/AppDialog.vue'
import ResourceState from '@/shared/components/ResourceState.vue'
import { useResource } from '@/shared/composables/useResource'
import { todayKey, validDateKey } from '@/shared/utils/date'
import { yearbookApi } from '../api/yearbook.api'

const props = defineProps<{ mode: 'random' | 'today' }>()
const emit = defineEmits<{ read: [date: string]; close: [] }>()
const auth = useAuthStore()
const random = props.mode === 'random'
const key = 'mylife.lastMemory.' + auth.user?.id
let previous: string | undefined
try {
  const stored = sessionStorage.getItem(key)
  if (stored && validDateKey(stored)) previous = stored
} catch { /* 禁用存储时仍可翻阅 */ }
const { data, loading, error, retry } = useResource(() => yearbookApi.memories(random, random ? previous : undefined))
watch(data, dates => {
  if (!random || !dates?.length) return
  try { sessionStorage.setItem(key, dates[0]) } catch { /* 下次允许重复 */ }
  emit('read', dates[0])
})
</script>

<template>
  <AppDialog v-if="!random || error || (data && !data.length)" visible width="430px"
    :title="random ? '随手翻一页' : '那年今日'" @close="emit('close')">
    <ResourceState :loading="loading" :error="error" @retry="retry">
      <p v-if="!data?.length">{{ random ? '还没有过去的记录。写下今天，明天就可以翻到这一页。' : '往年的今天还没有留下记录。' }}</p>
      <button v-for="date in data" :key="date" type="button" @click="emit('read', date)">
        <strong>{{ Number(todayKey().slice(0,4)) - Number(date.slice(0,4)) }} 年前</strong>
        <time>{{ date }}</time> →
      </button>
    </ResourceState>
  </AppDialog>
  <span v-else class="opening" role="status">正在翻页…</span>
</template>

<style scoped>
.opening { position:fixed; z-index:10; bottom:10vh; left:50%; transform:translateX(-50%); background:var(--surface); padding:14px; border-radius:12px }
button { width:100%; display:flex; gap:16px; align-items:center; padding:18px 10px; background:none; border:none; border-bottom:1px solid var(--line); color:var(--ink-2) }
button:hover { background:var(--accent-soft) }
strong { font:600 20px var(--font-serif); color:var(--warm); margin-right:auto }
p { color:var(--ink-2); line-height:1.9 }
</style>
