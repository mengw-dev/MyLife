import { onScopeDispose, ref, watch, type Ref } from 'vue'
import { journeyReduced } from './useJourneyPreferences'

export type BookArrival = 'live' | 'printed' | 'landing' | 'awakening'

export function useBookArrival(coverOpen: Ref<boolean>) {
  const phase = ref<BookArrival>('live')

  function reset() {
    phase.value = 'live'
  }

  function print() {
    phase.value = journeyReduced.value ? 'live' : 'printed'
  }

  function finishTurn() {
    coverOpen.value = false
    if (phase.value === 'printed') phase.value = 'landing'
  }

  function contact() {
    if (phase.value === 'landing') phase.value = 'awakening'
  }

  function skip() {
    reset()
    coverOpen.value = false
  }

  function leavePage() {
    if (!document.hidden || phase.value === 'live') return
    skip()
  }

  watch(coverOpen, open => { if (open) reset() })
  watch(journeyReduced, reduced => { if (reduced) reset() })
  document.addEventListener('visibilitychange', leavePage)
  onScopeDispose(() => document.removeEventListener('visibilitychange', leavePage))
  return { phase, print, finishTurn, contact, skip, reset }
}
