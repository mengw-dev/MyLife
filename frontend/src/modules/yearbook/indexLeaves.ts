import { computed, inject, onScopeDispose, ref, watch, type Ref } from 'vue'
import { inPlaceTurnKey } from './turnState'

type Dated = { date: string }
export type IndexLeaf<T> = { start: number; rows: T[] }

export function useWideIndex() {
  if (typeof matchMedia === 'undefined') return ref(false)
  const media = matchMedia('(min-width:900px)')
  const wide = ref(media.matches)
  const update = () => { wide.value = media.matches }
  media.addEventListener('change', update)
  onScopeDispose(() => media.removeEventListener('change', update))
  return wide
}

// 每页重新排月份标题。优先将同一天的篇目放在一起，单日超过一页时允许接排。
export function indexLeaves<T extends Dated>(rows: T[], height: number, rowHeight: number,
  monthHeight: number, visible: (row: T) => boolean): IndexLeaf<T>[] {
  const leaves: IndexLeaf<T>[] = []
  let used = 0
  for (let start = 0; start < rows.length;) {
    const date = rows[start].date
    let end = start + 1
    while (rows[end]?.date === date) end++
    const count = rows.slice(start, end).filter(visible).length
    const month = date.slice(0, 7)
    const heading = start > 0 && rows[start - 1].date.startsWith(month) ? 0 : monthHeight
    if (used + heading + count * rowHeight > height) used = 0
    for (let i = start; i < end; i++) {
      const cost = visible(rows[i]) ? rowHeight : 0
      if (!used || used + cost > height) {
        leaves.push({ start: i, rows: [] })
        used = monthHeight
      } else if (i === start) used += heading
      leaves[leaves.length - 1].rows.push(rows[i])
      used += cost
    }
    start = end
  }
  return leaves
}

// 上一页从右下角往回排，使跨月标题和同日折叠占用的空间也参与计算。
export function previousLeaves<T extends Dated>(rows: T[], height: number, line: number,
  month: number, visible: (row: T) => boolean) {
  const reversed = indexLeaves([...rows].reverse(), height, line, month, visible)
  return reversed.reverse().map(leaf => ({
    start: rows.length - leaf.start - leaf.rows.length, rows: leaf.rows.reverse(),
  }))
}

// 换尺寸时保留正在看的记录。
export function useIndexPages<T extends Dated>(list: Ref<HTMLElement | undefined>, rows: Ref<T[]>,
  enabled: Ref<boolean>, wide: Ref<boolean>, visible: (row: T) => boolean, query?: Ref<string>, backward?: Ref<boolean>) {
  const turn = inject(inPlaceTurnKey, undefined)
  const anchor = ref(0)
  const height = ref(0)
  const rowMin = ref(38)
  const measure = () => {
    const el = list.value
    if (!el || !enabled.value) return
    // 目录的列名在内容区内，搜索的结果计数在内容区外。另留两像素消化布局取整。
    const heading = el.querySelector<HTMLElement>('.index-heading')
    height.value = el.clientHeight - (heading?.offsetHeight ?? 0) - 2
    rowMin.value = parseInt(getComputedStyle(el).getPropertyValue('--index-row-min')) || 38
  }
  watch([list, enabled], ([el, active], _, cleanup) => {
    if (!el || !active) return
    measure()
    const observer = new ResizeObserver(measure)
    observer.observe(el)
    cleanup(() => observer.disconnect())
  }, { flush: 'post' })
  const count = computed(() => wide.value ? 2 : 1)
  const layout = computed(() => {
    if (!enabled.value) return { line: 0, month: 0, leaves: [{ start: 0, rows: rows.value }] }
    const space = height.value
    const min = query?.value ? 60 : rowMin.value
    const month = space < 420 ? 32 : 40
    const regular = query?.value ? 64 : Math.min(49, Math.max(min, Math.floor((space - month) / 10)))
    const arrange = (line: number, title: number) => ({
      line, month: title, leaves: (backward?.value ? previousLeaves : indexLeaves)(rows.value, space, line, title, visible),
    })
    // 跨月标题可能将最后一两条挤到下一面。只有能省下一次翻页时才略收紧行距。
    const normal = arrange(regular, month)
    if (backward) return normal
    const spreads = Math.ceil(normal.leaves.length / count.value)
    if (spreads <= 1) return normal
    for (let line = regular; line >= min; line--) {
      const compact = arrange(line, 32)
      if (Math.ceil(compact.leaves.length / count.value) < spreads) return compact
    }
    return normal
  })
  const style = computed(() => enabled.value ? {
    '--index-line': layout.value.line + 'px', '--index-month': layout.value.month + 'px',
  } : undefined)
  const leaves = computed(() => layout.value.leaves)
  const side = computed(() => {
    const next = leaves.value.findIndex(leaf => leaf.start > anchor.value)
    const current = (next < 0 ? leaves.value.length : next) - 1
    if (backward?.value) return current - (current + leaves.value.length) % count.value
    return Math.max(0, current - current % count.value)
  })
  const spread = computed(() => leaves.value.slice(Math.max(0, side.value), side.value + count.value))
  const first = computed(() => spread.value[0]?.start ?? 0)
  const end = computed(() => leaves.value[side.value + count.value]?.start ?? rows.value.length)
  function reveal(position: number) { anchor.value = Math.max(0, position) }
  let pending: number | undefined
  watch(rows, entries => {
    if (!entries.length) return
    reveal(backward?.value ? entries.length - 1 : Math.min(pending ?? 0, entries.length - 1))
    pending = undefined
  }, { flush: 'sync' })
  function turnTo(position: number) {
    turn?.(position < first.value ? -1 : 1, 'index')
    reveal(position)
  }
  function navigate(position: number, page: number, size: number, load: (page: number) => void) {
    const target = Math.floor(position / size) + 1
    if (target !== page) {
      pending = position % size
      load(target)
    } else turnTo(position % size)
  }
  return { spread, style, first, end, reveal, navigate, turnTo }
}
