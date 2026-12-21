import { computed, ref, watch } from 'vue'
import { defineStore } from 'pinia'
import { useAuthStore } from '@/stores/auth'
import { catalogPreference } from '@/modules/library/catalog'

export const sections = { journey: '年鉴', library: '记录库', search: '搜索' }
export type ReadingSection = keyof typeof sections
type Modes = Record<ReadingSection, boolean>

export const useReadingModes = defineStore('readingModes', () => {
  const auth = useAuthStore()
  const modes = ref<Modes>({ journey: true, library: true, search: true })
  const unified = ref(false)
  const animate = ref(true)
  const animateTurns = ref(true)
  const storageFailed = ref(false)
  const key = computed(() => 'mylife.reading.' + auth.user?.id)
  const storage = () => auth.user?.trial ? sessionStorage : localStorage

  watch(() => [auth.generation, auth.user?.id], () => {
    storageFailed.value = false
    unified.value = false
    animate.value = true
    animateTurns.value = true
    modes.value = { journey: true, library: catalogPreference(auth.user), search: true }
    if (!auth.user) return
    try {
      const saved = JSON.parse(storage().getItem(key.value) || 'null')
      if (saved && Object.keys(sections).every(k => typeof saved.modes?.[k] === 'boolean')) {
        modes.value = saved.modes
        unified.value = saved.unified === true
        animate.value = saved.animate !== false
        animateTurns.value = saved.animateTurns ?? animate.value
      } else {
        const previous = storage().getItem('mylife.indexMode.' + auth.user.id)
        if (previous) modes.value.search = previous === 'index'
      }
    } catch { storageFailed.value = true }
  }, { immediate: true })

  function save() {
    if (!auth.user) return
    try {
      storage().setItem(key.value, JSON.stringify({
        modes: modes.value, unified: unified.value, animate: animate.value, animateTurns: animateTurns.value,
      }))
      storageFailed.value = false
    } catch { storageFailed.value = true }
  }

  function change(section: ReadingSection, book: boolean) {
    if (unified.value) modes.value = { journey: book, library: book, search: book }
    else modes.value[section] = book
    save()
  }

  function sync(value: boolean) {
    unified.value = value
    change('journey', modes.value.journey)
  }

  function setAnimation(value: boolean) {
    animate.value = value
    save()
  }

  function setTurnAnimation(value: boolean) {
    animateTurns.value = value
    save()
  }

  function bookFor(source: unknown) {
    if (source === 'review' || source === 'diaries') return modes.value.library
    if (source === 'catalog') return true
    if (source === 'library') return false
    return source === 'search' ? modes.value.search : modes.value.journey
  }
  return { unified, modes, animate, animateTurns, storageFailed, sync, change, setAnimation, setTurnAnimation, bookFor }
})
