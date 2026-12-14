<script setup lang="ts">
import { computed, ref } from 'vue'
import { useRoute } from 'vue-router'
import type { MediaFile } from '@/shared/types/entities'
import { mediaApi } from '@/modules/media/api/media.api'
import { useResource } from '@/shared/composables/useResource'
import RecordKind from '@/shared/components/RecordKind.vue'
import { yearbookApi } from '../api/yearbook.api'

const props = defineProps<{ mediaId?: string; media?: MediaFile; caption?: string; date?: string }>()
const emit = defineEmits<{ navigate: [] }>()
const route = useRoute()
const returnQuery = computed(() => ({
  fromSearch: route.query.fromSearch,
  fromYearbook: route.query.fromYearbook,
  center: route.query.center,
  scale: route.query.scale,
  offset: route.query.offset,
}))
const flipped = ref(false)
const id = computed(() => props.media?.id || props.mediaId)
// 只有翻到背面才查询照片关联，不为相册缩略图预取。
const { data, error, loading, retry } = useResource(async () => {
  if (!flipped.value || !id.value) return null
  const [photo, entries] = await Promise.all([
    props.media || mediaApi.detail(id.value), yearbookApi.photoEntries(id.value),
  ])
  return { photo, entries }
})
</script>

<template>
  <div class="photo-frame">
    <div class="print" :class="{ flipped }">
      <div class="front" :inert="flipped"><slot /></div>
      <section class="back" :inert="!flipped" aria-label="照片背面">
        <template v-if="!id">
          <small>示例插图 · {{ date }}</small><p>{{ caption }}</p>
        </template>
        <span v-else-if="loading" role="status">正在读取题记…</span>
        <button v-else-if="error" class="quiet-button" @click="retry">重新读取照片资料</button>
        <template v-else-if="data">
          <small>{{ data.photo.takenDate ? '摄于 ' + data.photo.takenDate : '未填写拍摄日期' }}</small>
          <p>{{ data.photo.description || '这张照片还没有题记。' }}</p>
          <small>{{ data.entries.length ? '收录于' : '尚未关联日记或事件' }}</small>
          <RouterLink v-for="row in data.entries" :key="row.type + row.id"
            :to="{ name: 'timeline-entry', params: { date: row.date, type: row.type, id: row.id }, query: returnQuery }"
            @click="emit('navigate')">
            <RecordKind :type="row.type" /> {{ row.date }} · {{ row.title || '未命名记录' }}
          </RouterLink>
        </template>
      </section>
    </div>
    <button class="quiet-button" :aria-pressed="flipped" type="button" @click="flipped = !flipped">
      {{ flipped ? '翻回正面' : '翻看背面' }} ↻
    </button>
  </div>
</template>

<style scoped>
.photo-frame { min-width:0; text-align:center; perspective:1400px }
.print { transform-style:preserve-3d; position:relative; min-height:190px; margin-bottom:8px }
.front,.back { backface-visibility:hidden; border-radius:14px }
.front { display:grid; place-items:center; min-height:inherit }
.back {
  position:absolute; inset:0; overflow:auto; padding:clamp(16px,5%,42px); text-align:left;
  background:linear-gradient(125deg,var(--surface),var(--bg)); color:var(--ink);
  border:1px solid var(--line); box-shadow:inset 0 0 28px #6e51250a; transform:rotateY(180deg); overflow-wrap:anywhere;
}
small { color:var(--muted); font:var(--type-meta) }
p { margin:12px 0 28px; white-space:pre-wrap; font:500 clamp(18px,2vw,22px)/1.85 var(--font-serif) }
a :deep(.kind) { margin-right:7px }
a { display:block; padding:10px 0; border-top:1px solid var(--line); font-size:14px; color:var(--ink-2) }
a:hover { color:var(--accent-deep) }
.flipped { transform:rotateY(180deg) }
@media (prefers-reduced-motion:no-preference) {
  :root:not(.reduce-motion) .print { transition:transform .56s cubic-bezier(.25,.65,.2,1) }
}
</style>
