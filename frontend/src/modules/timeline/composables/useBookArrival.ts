import { computed, onScopeDispose, ref, shallowRef, watch, type Ref } from 'vue'
import type { StarSource } from '@/modules/yearbook/components/opening/yearbookStar'
import { journeyReduced } from './useJourneyPreferences'

export type BookArrival = 'covered' | 'printed' | 'flight' | 'awakening' | 'live'

export function useBookArrival(coverOpen: Ref<boolean>) {
  // 封面和扉页共用“书本遮住画布”状态。首帧直接由开关决定，不能等子组件挂载。
  const transition = ref<'printed' | 'flight' | 'awakening'>()
  const source = shallowRef<StarSource>()
  const phase = computed<BookArrival>(() => transition.value ?? (coverOpen.value ? 'covered' : 'live'))

  function reset() {
    transition.value = undefined
    source.value = undefined
  }

  function print(star: StarSource) {
    if (phase.value !== 'covered' || journeyReduced.value) return
    source.value = star
    transition.value = 'printed'
  }

  function finishTurn() {
    if (!coverOpen.value) return
    transition.value = phase.value === 'printed' && !journeyReduced.value ? 'flight' : undefined
    coverOpen.value = false
  }

  function land() {
    if (phase.value === 'flight') transition.value = 'awakening'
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
  return { phase, source, print, finishTurn, land, skip, reset }
}
