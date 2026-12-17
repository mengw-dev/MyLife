import { computed, nextTick, type Ref } from 'vue'
import { useReadingModes } from '@/modules/yearbook/readingModes'

export function useSearchMode(list: Ref<HTMLUListElement | undefined>) {
  const reading = useReadingModes()
  const asIndex = computed(() => reading.modes.search)

  async function changeMode(value: boolean) {
    const container = list.value
    const top = container?.getBoundingClientRect().top ?? 0
    const rows = Array.from(container?.querySelectorAll<HTMLElement>('.result-hit') ?? [])
    const anchor = rows.find(row => row.getBoundingClientRect().bottom > Math.max(0, top))
    const y = anchor?.getBoundingClientRect().top
    reading.change('search', value)
    await nextTick()
    if (!anchor?.isConnected || !container || y === undefined || container.scrollTop === 0 && window.scrollY === 0) return
    const dy = anchor.getBoundingClientRect().top - y
    if (container.scrollHeight > container.clientHeight + 1) container.scrollTop += dy
    else window.scrollBy({ top: dy })
  }
  return { asIndex, changeMode }
}
