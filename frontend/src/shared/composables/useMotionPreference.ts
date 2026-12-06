import { computed, readonly, ref, watch } from 'vue'

const storageKey = 'mylife.motion.reduce'
const system = matchMedia('(prefers-reduced-motion: reduce)')
const followsSystem = ref(system.matches)
const reducedByUser = ref(false)
try {
  reducedByUser.value = localStorage.getItem(storageKey) === 'true'
} catch { /* Use the system preference. */ }
system.addEventListener('change', () => { followsSystem.value = system.matches })

export const systemReducedMotion = readonly(followsSystem)
export const reducedMotion = computed({
  get: () => followsSystem.value || reducedByUser.value,
  set(value: boolean) {
    reducedByUser.value = value
    try { localStorage.setItem(storageKey, String(value)) } catch { /* Keep the setting for this visit. */ }
  },
})
watch(reducedMotion, value => {
  document.documentElement.classList.toggle('reduce-motion', value)
}, { immediate: true })
