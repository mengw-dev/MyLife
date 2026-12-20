import { computed, nextTick, type Ref } from 'vue'
import { useReadingModes } from '@/modules/yearbook/readingModes'

export function useSearchMode(list: Ref<HTMLElement | undefined>, reveal: (position: number) => void) {
  const reading = useReadingModes()
  const asIndex = computed(() => reading.modes.search)

  async function changeMode(value: boolean) {
    const container = list.value
    const top = container?.getBoundingClientRect().top ?? 0
    const rows = Array.from(container?.querySelectorAll<HTMLElement>('.result-hit') ?? [])
    const anchor = rows.find(row => row.getBoundingClientRect().bottom > Math.max(0, top))
    const y = anchor?.getBoundingClientRect().top
    if (value && anchor) reveal(Number(anchor.dataset.position))
    reading.change('search', value)
    await nextTick()
    if (value || !anchor || !container || y === undefined) return
    const target = Array.from(container.querySelectorAll<HTMLElement>('.result-hit'))
      .find(row => row.dataset.hit === anchor.dataset.hit)
    if (!target) return
    const dy = target.getBoundingClientRect().top - y
    if (container.scrollHeight > container.clientHeight + 1) container.scrollTop += dy
    else if (window.scrollY || Number(target.dataset.position)) window.scrollBy({ top: dy })
  }
  return { asIndex, changeMode }
}
