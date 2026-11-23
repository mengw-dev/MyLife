<script setup lang="ts">
import AppImage from '@/shared/components/AppImage.vue'
import RecordKind from '@/shared/components/RecordKind.vue'
import type { JourneyMemory } from '../types/journey'
defineProps<{ memory: JourneyMemory; demo: boolean }>()
defineEmits<{ open: []; read: []; retry: [] }>()
</script>

<template>
  <section class="memory" :aria-busy="memory.status === 'loading'">
    <div class="memory-body">
      <div>
        <RecordKind v-if="memory.entry" :type="memory.entry.type" />
        <h2>{{ memory.title }}</h2>
        <p v-if="memory.source !== 'empty' || memory.status !== 'ready'">{{ memory.summary }}</p>
      </div>
      <AppImage v-if="memory.cover" class="cover" :src="memory.cover" alt="回忆照片" />
    </div>
    <footer v-if="memory.status === 'ready'">
      <button type="button" class="primary-link" @click="$emit('open')">{{ memory.level === 'day' ? (memory.count ? '查看当天记录（' + memory.count + '）' : '打开这一天') : memory.level === 'year' ? '浏览这一年的月份' : '浏览这个月的日期' }}</button>
      <button v-if="memory.entry" type="button" class="quiet-button" @click="$emit('read')">阅读这篇{{ memory.entry.type === 'diary' ? '日记' : memory.entry.type === 'study' ? '学习记录' : '事件记录' }}</button>
    </footer>
    <button v-else-if="memory.status === 'error'" class="quiet-button" @click="$emit('retry')">重新读取</button>
  </section>
</template>

<style scoped>
.memory-body { display:grid; grid-template-columns:minmax(0,1fr) auto; align-items:start; gap:16px; padding:8px 0 20px; }
h2 { margin:6px 0 8px; font:500 23px/1.45 var(--font-serif); color:var(--ink); overflow-wrap:anywhere; }
p { color:var(--ink-2); font:15px/1.8 var(--font-sans); overflow-wrap:anywhere; max-height:32vh; overflow:auto; }
.cover { width:clamp(72px,18vw,122px); }
footer { display:flex; flex-wrap:wrap; gap:8px; padding-top:16px; border-top:1px solid var(--line); }
</style>
