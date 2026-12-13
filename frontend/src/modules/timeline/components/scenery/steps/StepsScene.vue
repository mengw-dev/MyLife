<script setup lang="ts">
import { computed, ref, watch } from 'vue'
import { useTheme } from '@/shared/composables/useTheme'
import { journeyReduced } from '../../../composables/useJourneyPreferences'
import type { CameraPosition } from '../../../utils/journeyTime'
import { seasonForMonth } from './wind'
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

watch([canvas, stage], ([surface, element], _, cleanup) => {
  if (!surface || !element) return
  cleanup(animateHillside(surface, element, () => ({
    season: season.value,
    month: props.month,
    night: isDark.value,
    position: props.position,
  })))
}, { flush: 'post' })
</script>

<template>
  <span ref="stage" class="steps" :data-season="season">
    <Transition name="season" :css="!journeyReduced">
      <span :key="displayed" class="painting" :style="{ backgroundImage: 'url(' + displayed + ')' }">
        <span class="canopy" />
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
  width: max(102%, 194cqh);
  height: 103%;
  top: -3%;
  left: 38%;
  transform: translateX(-38%);
  background-size: 100% 100%;
  background-repeat: no-repeat;
}
:root.dark[data-night="warm"] .painting { filter: sepia(.4) saturate(1.08) brightness(.91); }
:root.dark[data-night="neutral"] .painting { filter: saturate(.43); }
/* 主枝从画面右侧约 12% 高处伸入。只在上沿天空内羽化，石阶、山脊与村灯保持静止。 */
.canopy {
  position: absolute;
  inset: 0 0 66%;
  background-image: inherit;
  background-size: 100% calc(100% / .34);
  transform-origin: 100% 35%;
  transform: rotate(var(--sway, 0deg));
  mask-image: linear-gradient(90deg, transparent 21%, black 29%),
    linear-gradient(black 78%, transparent);
  mask-composite: intersect;
}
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
