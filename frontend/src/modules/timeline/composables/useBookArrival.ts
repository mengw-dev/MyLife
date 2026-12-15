import { computed, onScopeDispose, ref, watch, type Ref } from 'vue'
import { journeyReduced } from './useJourneyPreferences'

export type BookArrival = 'covered' | 'printed' | 'landing' | 'awakening' | 'live'

export function useBookArrival(coverOpen: Ref<boolean>) {
  // 封面和扉页共用“书本遮住画布”状态。首帧直接由开关决定，不能等子组件挂载。
  const transition = ref<'printed' | 'landing' | 'awakening'>()
  const phase = computed<BookArrival>(() => transition.value ?? (coverOpen.value ? 'covered' : 'live'))

  function reset() {
    transition.value = undefined
  }

  function print() {
    if (phase.value === 'covered' && !journeyReduced.value) transition.value = 'printed'
  }

  function finishTurn() {
    if (!coverOpen.value) return
    transition.value = phase.value === 'printed' && !journeyReduced.value ? 'landing' : undefined
    coverOpen.value = false
  }

  function contact() {
    if (phase.value === 'landing') transition.value = 'awakening'
  }

  function skip() {
    reset()
    coverOpen.value = false
  }

  function leavePage() {
    if (document.hidden && transition.value) skip()
  }

  watch(coverOpen, open => { if (open) reset() }, { flush: 'sync' })
  watch(journeyReduced, reduced => { if (reduced && transition.value) skip() })
  document.addEventListener('visibilitychange', leavePage)
  onScopeDispose(() => document.removeEventListener('visibilitychange', leavePage))
  return { phase, print, finishTurn, contact, skip, reset }
}
