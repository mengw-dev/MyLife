import { readonly, ref } from 'vue'

export type ThemePreference = 'light' | 'dark' | 'system'
const key = 'mylife.theme'
const system = matchMedia('(prefers-color-scheme: dark)')
const preference = ref<ThemePreference>('system')
const isDark = ref(false)
try {
  const saved = localStorage.getItem(key)
  if (saved === 'light' || saved === 'dark') preference.value = saved
} catch { /* Use the system preference. */ }

function applyDocumentTheme() {
  isDark.value = preference.value === 'dark' || (preference.value === 'system' && system.matches)
  document.documentElement.classList.toggle('dark', isDark.value)
  document.querySelector('meta[name="theme-color"]')?.setAttribute('content', isDark.value ? '#1a1613' : '#f5f4f0')
}
system.addEventListener('change', applyDocumentTheme)
applyDocumentTheme()

export function useTheme() {
  return {
    preference: readonly(preference),
    isDark: readonly(isDark),
    setTheme(value: ThemePreference) {
      preference.value = value
      applyDocumentTheme()
      try { localStorage.setItem(key, value) } catch { /* Keep the setting for this session. */ }
    },
  }
}
