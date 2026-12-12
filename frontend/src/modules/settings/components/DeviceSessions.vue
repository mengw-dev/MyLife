<script setup lang="ts">
import { ref } from 'vue'
import { del, get } from '@/shared/api/http'
import { useResource } from '@/shared/composables/useResource'
import ResourceState from '@/shared/components/ResourceState.vue'

interface DeviceSession {
  key: string
  lastActiveAt: string
  current: boolean
}

const quiet = { quiet:true }
const { data, loading, error, retry } = useResource(() =>
  get<DeviceSession[]>('/auth/sessions', undefined, quiet))
const busy = ref(false)
const message = ref('')
const timeFormat = new Intl.DateTimeFormat('zh-CN', { dateStyle:'medium', timeStyle:'short' })

async function revoke(key: string) {
  busy.value = true
  message.value = ''
  try {
    await del('/auth/sessions/' + key, quiet)
    message.value = '已结束所选会话。'
    retry()
  } catch (cause) {
    message.value = cause instanceof Error ? cause.message : '暂时无法结束会话。'
  } finally {
    busy.value = false
  }
}
</script>

<template>
  <ResourceState :loading="loading" :error="error" @retry="retry">
    <ul v-if="data?.length" class="devices">
      <li v-for="session in data" :key="session.key" :class="{ current: session.current }">
        <div>
          <strong>{{ session.current ? '当前设备' : '其他设备' }}</strong>
          <span>最后在线 {{ timeFormat.format(new Date(session.lastActiveAt)) }}</span>
        </div>
        <button v-if="!session.current" class="quiet-button" type="button" :disabled="busy" @click="revoke(session.key)">退出此设备</button>
      </li>
    </ul>
    <button v-if="data?.some(session => !session.current)" type="button" class="quiet-button" :disabled="busy" @click="revoke('others')">
      退出其他设备，保留本机
    </button>
    <p v-if="message" role="status">{{ message }}</p>
  </ResourceState>
</template>

<style scoped>
.devices { display:grid; list-style:none; padding:0; margin:8px 0; gap:8px; }
.devices li { display:flex; justify-content:space-between; align-items:center; gap:10px; }
.devices span { display:block; color:var(--muted); font:var(--type-meta); }
.devices li { padding:14px 10px; border-bottom:1px solid var(--line); flex-wrap:wrap; }
.devices li.current { order:-1; background:var(--accent-soft); border-radius:12px; border:0; }
</style>
