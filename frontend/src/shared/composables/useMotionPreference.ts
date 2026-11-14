import { ref } from 'vue'
// One app-wide listener; both the appearance control and timeline use the same preference.
const system = matchMedia('(prefers-reduced-motion: reduce)')
export const reducedMotion = ref(system.matches)
system.addEventListener('change', () => { reducedMotion.value = system.matches })
