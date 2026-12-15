<script setup lang="ts">
import { computed, ref, watch } from 'vue'
import { useTheme } from '@/shared/composables/useTheme'
import type { CameraPosition } from '../../../utils/journeyTime'
import { seasonForMonth } from './wind'
import { canopyLayout } from './canopy'
import CanopyLayers from './CanopyLayers.vue'
import { animateHillside } from './animateHillside'

const props = defineProps<{
  animated: boolean
  month?: number
  position?: CameraPosition
}>()

const { isDark } = useTheme()
const season = computed(() => seasonForMonth(props.month))
const paintings = import.meta.glob<string>('/src/assets/scenes/steps/*.webp', {
  eager: true, import: 'default', query: '?url',
})
const source = computed(() => {
  const name = season.value + (isDark.value ? '-night' : '-day')
  return paintings['/src/assets/scenes/steps/' + name + '.webp']
})
const displayed = ref(source.value)
const canvas = ref<HTMLCanvasElement>()
const stage = ref<HTMLElement>()
const viewport = ref({ width: 0, height: 0 })
const layout = computed(() => canopyLayout(viewport.value.width, viewport.value.height))

watch(stage, (element, _, cleanup) => {
  if (!element) return
  const resize = new ResizeObserver(([{ contentRect }]) => {
    viewport.value = { width: contentRect.width, height: contentRect.height }
  })
  resize.observe(element)
  cleanup(() => resize.disconnect())
})

// 飞快滑过的月份不请求图片。等下一景解码成功再交接，过期结果不能覆盖新位置。
watch(source, (url, _, cleanup) => {
  if (url === displayed.value) return
  let obsolete = false
  const timer = window.setTimeout(async () => {
    const image = new Image()
    image.src = url
    try {
      await image.decode()
      if (!obsolete) displayed.value = url
    } catch { /* 保留上一帧和主题底色。 */ }
  }, 110)
  cleanup(() => {
    obsolete = true
    window.clearTimeout(timer)
  })
})

watch([canvas, stage, viewport], ([surface, element, size], _, cleanup) => {
  if (!surface || !element || !size.width || !size.height) return
  cleanup(animateHillside(surface, element, size, () => ({
    season: season.value,
    month: props.month,
    night: isDark.value,
    position: props.position,
  })))
}, { flush: 'post' })
</script>

<template>
  <span ref="stage" class="steps" :data-season="season">
    <Transition v-if="layout.width" name="season" :css="animated">
      <span :key="displayed" class="painting">
        <img class="painting-base" :src="displayed" alt="" data-paper-layer="fill">
        <CanopyLayers :source="displayed" :layout="layout" />
      </span>
    </Transition>
    <canvas v-if="animated" ref="canvas" />
  </span>
</template>

<style scoped>
.steps {
  position: absolute;
  inset: 0;
  overflow: hidden;
  isolation: isolate;
  container-type: size;
  background: var(--bg);
  --mist: var(--surface);
  --density: 61%;
  --edge: 15%;
}
:root.dark .steps {
  --mist: var(--bg);
  --density: 52%;
  --edge: 12%;
}
:root.dark[data-night="warm"] .steps {
  --density: 54%;
  --edge: 23%;
}
:root.dark[data-night="neutral"] .steps { --edge: 18%; }
.painting {
  position: absolute;
  --painting-width: max(102cqw, 194cqh);
  --painting-offset: calc((var(--painting-width) - 100cqw) * .38);
  width: var(--painting-width);
  height: 103%;
  top: -3%;
  left: calc(-1 * var(--painting-offset));
}
.painting-base { position: absolute; inset: 0; width: 100%; height: 100%; }
/* 分层就绪前不闪现原画中的长枝条。 */
.painting:has(.pending) { visibility: hidden; }
:root.dark[data-night="warm"] .painting { filter: sepia(.4) saturate(1.08) brightness(.91); }
:root.dark[data-night="neutral"] .painting { filter: saturate(.43); }
.season-enter-active { transition: opacity .8s ease-in-out; }
.season-enter-from { opacity: 0; }
.season-leave-active { transition: opacity .8s step-end; }
.season-leave-to { opacity: 0; }

.steps::after {
  content: '';
  position: absolute;
  inset: 0;
  --veil: color-mix(in srgb, var(--mist) var(--density), transparent);
  --fringe: color-mix(in srgb, var(--mist) var(--edge), transparent);
  background: linear-gradient(var(--fringe), var(--veil) 44% 69%, var(--fringe) 98%);
}
.level-year .steps::after {
  background:
    radial-gradient(ellipse 56% 23% at 50% 90%, var(--veil) 28%, transparent),
    linear-gradient(var(--fringe), var(--veil) 41% 61%, var(--fringe) 94%);
}
canvas {
  position: absolute;
  inset: 0;
  width: 100%;
  height: 100%;
  z-index: 1;
}
</style>
