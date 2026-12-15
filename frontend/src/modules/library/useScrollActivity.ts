import { onScopeDispose, ref } from 'vue'

// 两栏分别计时，滚动结束后再淡出。原生滚动条始终保留拖动区域。
export function useScrollActivity() {
  const scrolling = ref(false)
  let timer: number | undefined

  function onScroll() {
    scrolling.value = true
    window.clearTimeout(timer)
    timer = window.setTimeout(() => { scrolling.value = false }, 850)
  }

  onScopeDispose(() => window.clearTimeout(timer))
  return { scrolling, onScroll }
}
