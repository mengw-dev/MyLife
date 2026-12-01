import { readonly, ref } from 'vue'

export type ReadingSize = 'standard' | 'large' | 'extra-large'
const storageKey = 'mylife.readingSize'
const selected = ref<ReadingSize>('standard')

try {
  const stored = localStorage.getItem(storageKey)
  if (stored === 'large' || stored === 'extra-large') selected.value = stored
} catch { /* Use the standard size when storage is unavailable. */ }

function applyReadingSize(size: ReadingSize) {
  document.documentElement.dataset.readingSize = size
}

export function initializeReadingSize() {
  applyReadingSize(selected.value)
}

export function useReadingSize() {
  function setReadingSize(size: ReadingSize) {
    selected.value = size
    applyReadingSize(size)
    try { localStorage.setItem(storageKey, size) } catch { /* Apply to this tab even if saving is unavailable. */ }
  }
  return { readingSize: readonly(selected), setReadingSize }
}
