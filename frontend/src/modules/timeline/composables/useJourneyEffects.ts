import { onMounted, onUnmounted, ref, watch } from 'vue'
import { journeyReduced } from './useJourneyPreferences'
import { clamp, type CameraPosition } from '../utils/journeyTime'

// 首次进入主画布才展开。缩放、拖动、键盘导航都能立刻接管，编辑预览不播放。
export function useJourneyEffects(position: () => CameraPosition, preview: boolean) {
  const opening = ref(!preview && !journeyReduced.value)
  const shift = ref(0)
  const resting = ref(false)

  function skipOpening() {
    opening.value = false
  }

  if (!preview) {
    watch(journeyReduced, reduced => {
      if (reduced) skipOpening()
    })
    let openingTimer: number
    onMounted(() => { openingTimer = window.setTimeout(skipOpening, 1500) })
    onUnmounted(() => window.clearTimeout(openingTimer))

    watch(() => [position().center, position().scale, journeyReduced.value, opening.value] as const,
      ([center, scale, reduced, entering], previous, cleanup) => {
        resting.value = false
        if (reduced || entering) {
          shift.value = 0
          return
        }
        // 只取本次平移增量，避免跨年定位或比例变动把背景甩出画布。
        const delta = previous && previous[1] === scale ? (previous[0] - center) * scale : 0
        shift.value = clamp(shift.value + delta * .055, -16, 16)
        const timer = window.setTimeout(() => {
          resting.value = true
          shift.value = 0
        }, 210)
        cleanup(() => window.clearTimeout(timer))
      }, { immediate: true })
  }
  return { opening, shift, resting, skipOpening }
}
