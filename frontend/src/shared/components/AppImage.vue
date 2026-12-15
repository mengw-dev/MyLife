<script setup lang="ts">
import { ref, watch } from 'vue'

const props = withDefaults(defineProps<{
  src?: string | null
  alt?: string
  ratio?: string
  natural?: boolean
  loading?: 'eager' | 'lazy'
}>(), {
  src: null,
  alt: '',
  ratio: '4 / 3',
  loading: 'lazy',
})

const failed = ref(false)

watch(() => props.src, () => { failed.value = false })

function onError() {
  failed.value = true
}
</script>

<template>
  <div class="app-image" :class="{ natural }" :style="{ aspectRatio: natural && src && !failed ? undefined : ratio }">
    <img
      v-if="src && !failed"
      :src="src"
      :alt="alt"
      :loading="loading"
      decoding="async"
      @error="onError"
    />
    <div v-else class="image-fallback" :role="alt ? 'img' : undefined"
      :aria-label="alt ? alt + '（图片不可用）' : undefined" :aria-hidden="alt ? undefined : true">
      <span aria-hidden="true">▧</span>
    </div>
  </div>
</template>

<style scoped>
.app-image {
  position: relative;
  overflow: hidden;
  border-radius: var(--radius);
  border: 1px solid var(--line);
  background: var(--bg-soft);
}
img {
  width: 100%;
  height: 100%;
  object-fit: cover;
}
.image-fallback {
  position: absolute;
  inset: 0;
  display: flex;
  align-items: center;
  justify-content: center;
  color: var(--line-strong);
  font-size: 22px;
}
.app-image.natural { border:none; background:none; display:grid; place-items:center; }
.natural img { height:auto; width:auto; max-width:100%; max-height:var(--reading-photo-height, min(56dvh,560px)); object-fit:contain; border-radius:14px; }
</style>
