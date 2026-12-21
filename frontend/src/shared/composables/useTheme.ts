import { readonly, ref } from 'vue'

export type ThemePreference = 'light' | 'dark' | 'system'
export type NightTint = 'plum' | 'warm' | 'neutral'
export type PaperFeel = 'grain' | 'plain' | 'linen' | 'velvet' | 'xuan'
const key = 'mylife.theme'
const nightKey = 'mylife.night'
const paperKey = 'mylife.paper'
const system = matchMedia('(prefers-color-scheme: dark)')
const preference = ref<ThemePreference>('system')
const isDark = ref(false)
const night = ref<NightTint>('plum')
const paper = ref<PaperFeel>('linen')
try {
  const saved = localStorage.getItem(key)
  if (saved === 'light' || saved === 'dark') preference.value = saved
  const savedNight = localStorage.getItem(nightKey)
  if (savedNight === 'warm' || savedNight === 'neutral') night.value = savedNight
  const savedPaper = localStorage.getItem(paperKey)
  if (savedPaper === 'grain' || savedPaper === 'plain' || savedPaper === 'linen' || savedPaper === 'velvet' || savedPaper === 'xuan') paper.value = savedPaper
} catch { /* Use the system preference. */ }

const nightBackground: Record<NightTint, string> = { plum: '#2d283b', warm: '#3e362c', neutral: '#343438' }

function applyDocumentTheme() {
  isDark.value = preference.value === 'dark' || (preference.value === 'system' && system.matches)
  const root = document.documentElement
  root.classList.toggle('dark', isDark.value)
  root.classList.toggle('plain-paper', paper.value === 'plain')
  root.dataset.paper = paper.value
  root.dataset.night = night.value
  root.style.background = isDark.value ? nightBackground[night.value] : '#f5f1eb'
  document.querySelector('meta[name="theme-color"]')?.setAttribute('content', isDark.value ? nightBackground[night.value] : '#f5f1eb')
}
system.addEventListener('change', applyDocumentTheme)
applyDocumentTheme()

export function useTheme() {
  return {
    preference: readonly(preference),
    isDark: readonly(isDark),
    night: readonly(night),
    paper: readonly(paper),
    setPaper(value: PaperFeel) {
      paper.value = value
      applyDocumentTheme()
      try { localStorage.setItem(paperKey, value) } catch { /* Keep the setting for this session. */ }
    },
    setTheme(value: ThemePreference) {
      preference.value = value
      applyDocumentTheme()
      try { localStorage.setItem(key, value) } catch { /* Keep the setting for this session. */ }
    },
    setNight(value: NightTint) {
      night.value = value
      applyDocumentTheme()
      try { localStorage.setItem(nightKey, value) } catch { /* Keep the setting for this session. */ }
    },
  }
}
