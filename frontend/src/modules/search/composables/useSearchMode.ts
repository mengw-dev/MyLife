import { computed, nextTick, ref, watch, type Ref } from 'vue'
import { useAuthStore } from '@/stores/auth'

export function useSearchMode(list: Ref<HTMLUListElement | undefined>) {
  const auth = useAuthStore()
  const asIndex = ref(false)
  const storage = () => auth.user?.trial ? sessionStorage : localStorage
  const key = computed(() => 'mylife.indexMode.' + auth.user?.id)
  watch(() => auth.generation, () => {
    asIndex.value = false
    try { asIndex.value = storage().getItem(key.value) === 'index' } catch { /* 禁用存储时沿用经典列表 */ }
  }, { immediate: true })

  async function changeMode(value: boolean) {
    const container = list.value
    const top = container?.getBoundingClientRect().top ?? 0
    const rows = Array.from(container?.querySelectorAll<HTMLElement>('.result-hit') ?? [])
    const anchor = rows.find(row => row.getBoundingClientRect().bottom > Math.max(0, top))
    const y = anchor?.getBoundingClientRect().top
    asIndex.value = value
    try { storage().setItem(key.value, value ? 'index' : 'list') } catch { /* 本次仍生效 */ }
    await nextTick()
    if (!anchor?.isConnected || !container || y === undefined || container.scrollTop === 0 && window.scrollY === 0) return
    const dy = anchor.getBoundingClientRect().top - y
    if (container.scrollHeight > container.clientHeight + 1) container.scrollTop += dy
    else window.scrollBy({ top: dy })
  }
  return { asIndex, changeMode }
}
