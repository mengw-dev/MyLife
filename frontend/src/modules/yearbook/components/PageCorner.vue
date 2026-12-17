<script setup lang="ts">
import { computed, ref } from 'vue'
import { ElMessage } from 'element-plus'
import { useAuthStore } from '@/stores/auth'
import type { EntryType } from '@/modules/timeline/types/timeline'
import { yearbookApi } from '../api/yearbook.api'
import { refreshBookmarks, useBookmarks } from '../reading'

const props = defineProps<{ inline?: boolean; type: EntryType; id: string; bookmarks?: ReturnType<typeof useBookmarks> }>()
const auth = useAuthStore()
const { data, error, loading, retry } = props.bookmarks ?? useBookmarks()
const saving = ref(false)
const folded = computed(() => !!data.value?.some(row => row.type === props.type && row.id === props.id))
const label = computed(() => error.value ? '重新读取折页' : folded.value ? '抚平折角' : '折起这一页')
async function toggle() {
  if (error.value) return retry()
  const generation = auth.generation
  saving.value = true
  try {
    await yearbookApi.fold(props.type, props.id, !folded.value)
    if (generation === auth.generation) refreshBookmarks()
  } catch (cause) {
    if (generation === auth.generation) ElMessage.error(cause instanceof Error ? cause.message : '折页未保存')
  } finally { saving.value = false }
}
</script>

<template>
  <button type="button" class="page-corner" :class="{ inline }" :aria-label="label" :title="label" :aria-pressed="folded"
    :disabled="loading || saving" @click="toggle"><span v-if="error">↻</span>
    <svg v-else-if="inline" viewBox="0 0 24 24" width="19" height="19" aria-hidden="true"
      stroke="currentColor" stroke-linejoin="round" stroke-width="1.6" :fill="folded ? 'currentColor' : 'none'">
      <path d="M5 3h14v18l-7-5-7 5z"/>
    </svg>
  </button>
</template>

<style scoped>
.page-corner {
  position:absolute; top:0; right:0; width:44px; height:44px; border:0;
  background:none; color:var(--accent-deep); display:grid; place-items:center;
}
.page-corner::after {
  content:''; position:absolute; right:5px; top:5px; width:30px; height:30px;
  clip-path:polygon(0 0,100% 100%,0 100%); border-radius:2px 0 2px 6px;
  background:linear-gradient(45deg,var(--line-strong),var(--surface) 48%,var(--line-strong) 51%);
  transform-origin:top right; transform:scale(.65);
}
.page-corner:has(span)::after { display:none }
.page-corner:hover::after,.page-corner:focus-visible::after { transform:scale(.86) }
.page-corner[aria-pressed=true]::after {
  background:linear-gradient(45deg,#926333,#e3ae62 26%,#ffe9b6 50%,#98632c 53%);
  transform:scale(1);
}
@media (prefers-reduced-motion:no-preference) {
  :root:not(.reduce-motion) .page-corner::after { transition:transform .26s ease }
}
.page-corner.inline { position:static; color:var(--muted); width:36px; }
.page-corner.inline::after { display:none; }
.page-corner.inline:is(:hover,[aria-pressed=true]) { color:var(--warm); }
</style>
