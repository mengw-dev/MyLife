import { readonly, ref } from 'vue'

export type ThemePreference = 'light' | 'dark' | 'system'
const key = 'mylife.theme'
const system = matchMedia('(prefers-color-scheme: dark)')
const preference = ref<ThemePreference>('system')
try {
  const saved = localStorage.getItem(key)
  if (saved === 'light' || saved === 'dark') preference.value = saved
} catch { /* Use the system preference. */ }

function applyDocumentTheme() {
  document.documentElement.classList.toggle('dark',
    preference.value === 'dark' || (preference.value === 'system' && system.matches))
}
system.addEventListener('change', applyDocumentTheme)
applyDocumentTheme()

export function useTheme() {
  return {
    preference: readonly(preference),
    setTheme(value: ThemePreference) {
      preference.value = value
      applyDocumentTheme()
      try { localStorage.setItem(key, value) } catch { /* Keep the setting for this session. */ }
    },
  }
}
