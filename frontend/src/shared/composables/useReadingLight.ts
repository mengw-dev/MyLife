import { readonly, ref } from 'vue'

export const readingLights = { auto: '随主题', window: '晴窗', lamp: '暖灯', off: '素净' } as const
type ReadingLight = keyof typeof readingLights

const key = 'mylife.readingLight'
const choice = ref<ReadingLight>('auto')
try {
  const saved = localStorage.getItem(key)
  if (saved && Object.hasOwn(readingLights, saved)) choice.value = saved as ReadingLight
} catch { /* 禁止存储时保留随主题模式。 */ }

export const readingLight = readonly(choice)
export function setReadingLight(value: ReadingLight) {
  choice.value = value
  try { localStorage.setItem(key, value) } catch { /* 仅本次浏览生效。 */ }
}
