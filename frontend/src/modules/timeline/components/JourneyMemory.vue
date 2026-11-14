<script setup lang="ts">
import AppImage from '@/shared/components/AppImage.vue'
import type { JourneyMemory } from '../types/journey'
defineProps<{ memory: JourneyMemory }>()
defineEmits<{ open: []; retry: [] }>()
</script>
<template>
  <section class="journey-memory" aria-label="当前时间的回忆" aria-live="polite" :aria-busy="memory.status === 'loading'">
    <AppImage v-if="memory.cover" class="memory-cover" :src="memory.cover" alt="这段回忆的代表图片" ratio="4 / 3" />
    <div class="memory-copy"><p class="folio-kicker">{{ memory.label }}{{ memory.future ? ' · 未来日期' : '' }}<span v-if="memory.source === 'entry'"> · 记录片段</span><span v-else-if="memory.source === 'profile'"> · 年度介绍</span></p>
      <h1>{{ memory.title }}</h1><p class="memory-summary">{{ memory.summary }}</p>
    </div>
    <button v-if="memory.status === 'error'" class="quiet-button" @click="$emit('retry')">重新读取</button>
    <button v-else class="memory-open" :disabled="memory.status !== 'ready'" @click="$emit('open')">{{ memory.level === 'day' ? '阅读这一天' : '走近这段时光' }} <span aria-hidden="true">↗</span></button>
  </section>
</template>
<style scoped>
.journey-memory { display:flex; align-items:center; gap:24px; padding:20px 4px; border-top:1px solid var(--line); min-height:134px; }.memory-cover { flex:none; width:96px; }.memory-copy { flex:1; min-width:0; }
h1 { font:500 clamp(21px,2.3vw,28px)/1.5 var(--font-serif); margin:5px 0; overflow-wrap:anywhere; }.memory-summary { font-size:13px; color:var(--muted); display:-webkit-box; -webkit-line-clamp:2; -webkit-box-orient:vertical; overflow:hidden; overflow-wrap:anywhere; }
.memory-open { background:none; border:0; color:var(--accent-deep); font:500 13px var(--font-sans); min-height:44px; padding:8px; white-space:nowrap; }.memory-open span { margin-left:10px; }.memory-open:disabled { opacity:.5; }
@media(max-width:600px) { .journey-memory { gap:12px; flex-wrap:wrap; }.memory-cover { width:64px; }.memory-copy { flex-basis:calc(100% - 90px); }.memory-open { margin-left:auto; } }
</style>
