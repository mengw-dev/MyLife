import { onScopeDispose, ref, watch, type Ref } from 'vue'
import { journeyReduced } from './useJourneyPreferences'

export type BookArrival = 'live' | 'printed' | 'awakening'

export function useBookArrival(coverOpen: Ref<boolean>) {
  const phase = ref<BookArrival>('live')
  let timer: ReturnType<typeof setTimeout> | undefined

  function reset() {
    clearTimeout(timer)
    phase.value = 'live'
  }

  function print() {
    reset()
    if (!journeyReduced.value) phase.value = 'printed'
  }

  // 不拦截手势，第一下按住、滚轮和键盘操作直接交给原有的时间线。
  function awaken() {
    if (coverOpen.value || phase.value !== 'printed') return
    clearTimeout(timer)
    phase.value = 'awakening'
    timer = setTimeout(reset, 1380)
  }

  function finishTurn() {
    coverOpen.value = false
    if (phase.value === 'printed') timer = setTimeout(awaken, 520)
  }

  function skip() {
    reset()
    coverOpen.value = false
  }

  watch(coverOpen, open => { if (open) reset() })
  watch(journeyReduced, reduced => { if (reduced) reset() })
  onScopeDispose(reset)
  return { phase, print, finishTurn, awaken, skip, reset }
}
