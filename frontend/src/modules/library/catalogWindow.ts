import type { PageResponse } from '@/shared/types/http'
import type { LibraryItem } from './library'

type Batch = PageResponse<LibraryItem>
type ReadBatch = (page: number) => Promise<Batch>

// 同一筛选内相邻书页往往共用一批数据。限制缓存寿命和数量，失败后允许直接重试。
export function recentBatches(read: ReadBatch): ReadBatch {
  const cache = new Map<number, Promise<Batch>>()
  let expires = 0
  return page => {
    if (Date.now() >= expires) {
      cache.clear()
      expires = Date.now() + 15000
    }
    const saved = cache.get(page)
    if (saved) return saved
    const pending = read(page)
    if (cache.size >= 10) cache.delete(cache.keys().next().value!)
    cache.set(page, pending)
    void pending.catch(() => {
      if (cache.get(page) === pending) cache.clear()
    })
    return pending
  }
}

// 服务端按日期倒序分页。纸面按日期正序，保留同日篇目的原顺序。
// position 从 1 开始，向前翻时是上一个跨页的末条。旧链接和日历仍能按服务端页号定位。
export async function readCatalogWindow(read: ReadBatch, page: number, position: number | undefined,
  backward: boolean, days: number) {
  const batch = await read(page)
  const { total, pageSize, pages } = batch
  if (!total || page > pages) return { ...batch, offset: 0 }
  const ordinal = position ?? (backward ? total : Math.max(1, total - page * pageSize + 1))
  const pivot = Math.max(0, total - ordinal)
  let firstPage = Math.floor(pivot / pageSize) + 1
  let lastPage = firstPage
  async function load(n: number) {
    const part = n === page ? batch : await read(n)
    if (part.total !== total || !part.records.length) throw new Error('目录有变动，请重新加载。')
    return part.records
  }
  let records = await load(firstPage)
  let index = pivot % pageSize
  const date = records[index].date
  // 先补齐定位日，再沿翻阅方向多取一天，避免把边界处同一天的多篇记录拆开。
  if (backward) {
    while (firstPage > 1 && records[0].date === date) {
      const part = await load(--firstPage)
      index += part.length
      records = part.concat(records)
    }
    while (index > 0 && records[index - 1].date === date) index--
    records = records.slice(index)
  } else {
    while (lastPage < pages && records.at(-1)?.date === date) records = records.concat(await load(++lastPage))
    while (records[index + 1]?.date === date) index++
    records = records.slice(0, index + 1)
  }
  const dates = new Set(records.map(row => row.date))
  while (dates.size <= days && (backward ? lastPage < pages : firstPage > 1)) {
    const part = await load(backward ? ++lastPage : --firstPage)
    for (const row of part) dates.add(row.date)
    records = backward ? records.concat(part) : part.concat(records)
  }
  const offset = backward ? Math.max(0, total - lastPage * pageSize)
    : total - (firstPage - 1) * pageSize - records.length
  records.sort((a, b) => a.date < b.date ? -1 : a.date > b.date ? 1 : 0)
  return { ...batch, records, offset }
}
