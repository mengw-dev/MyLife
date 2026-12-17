import { computed, onScopeDispose, ref, shallowRef, watch, type Ref } from 'vue'
import type { StarSource } from '@/modules/yearbook/components/opening/yearbookStar'
import { journeyReduced } from './useJourneyPreferences'

type ReturnPhase = 'preparing' | 'marking' | 'drying'
type Transition = 'printed' | 'flight' | 'awakening' | ReturnPhase
export type BookArrival = 'covered' | 'live' | Transition

export function useBookArrival(coverOpen: Ref<boolean>, reduced: Readonly<Ref<boolean>> = journeyReduced) {
  // 封面和扉页共用“书本遮住画布”状态。首帧直接由开关决定，不能等子组件挂载。
  const transition = ref<Transition>()
  const source = shallowRef<StarSource>()
  const phase = computed<BookArrival>(() => transition.value ?? (coverOpen.value ? 'covered' : 'live'))

  const closing = computed(() => ['preparing', 'marking', 'drying'].includes(phase.value))

  function returnToCover() {
    if (phase.value !== 'live') return
    coverOpen.value = true
    if (!reduced.value) transition.value = 'preparing'
  }

  function mark() {
    if (phase.value !== 'preparing') return
    transition.value = 'marking'
  }

  function dry() {
    if (phase.value === 'marking') transition.value = 'drying'
  }

  function seal() {
    if (phase.value === 'drying') reset()
  }

  function reset() {
    transition.value = undefined
    source.value = undefined
  }

  function print(star: StarSource) {
    if (phase.value !== 'covered' || reduced.value) return
    source.value = star
    transition.value = 'printed'
  }

  function finishTurn() {
    if (!coverOpen.value) return
    transition.value = phase.value === 'printed' && !reduced.value ? 'flight' : undefined
    coverOpen.value = false
  }

  function land() {
    if (phase.value === 'flight') transition.value = 'awakening'
  }

  function skip() {
    reset()
    coverOpen.value = false
  }

  function settle() {
    if (closing.value) reset()
    else skip()
  }

  function leavePage() {
    if (document.hidden && transition.value) settle()
  }

  watch(coverOpen, open => { if (open) reset() }, { flush: 'sync' })
  watch(reduced, reduced => { if (reduced && transition.value) settle() })
  document.addEventListener('visibilitychange', leavePage)
  onScopeDispose(() => document.removeEventListener('visibilitychange', leavePage))
  return { phase, source, print, finishTurn, land, skip, reset, closing, returnToCover, mark, dry, seal }
}
