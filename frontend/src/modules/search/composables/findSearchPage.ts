import { fetchEntry } from '@/modules/timeline/api/timeline.api'
import { mediaApi } from '@/modules/media/api/media.api'
import { timestampDate, validDateKey } from '@/shared/utils/date'
import { search, type SearchParams } from '../api/search.api'

// 返回时仅在原页找不到标识才请求。按日期倒序，计算此前条数，再在同日内核对类型和 ID。
export async function findSearchPage(type: string, id: string, previousDate: string,
  filter: SearchParams & { pageSize: number }, active: () => boolean) {
  if (!id || !/^[0-9]+$/.test(id)) return
  let date = previousDate
  if (type === 'diary' || type === 'study' || type === 'event') {
    date = (await fetchEntry(type, id)).date
  } else if (type === 'media') {
    const media = await mediaApi.detail(id)
    date = media.takenDate || timestampDate(media.createdAt)
  } else if (type !== 'note') return
  if (!active() || !validDateKey(date) || (filter.from && date < filter.from) || (filter.to && date > filter.to)) return
  const day = { ...filter, from: date, to: date, pageSize: 100 }
  let result = await search({ ...day, page: 1 })
  if (!active() || !result.total) return
  const throughDay = await search({ ...filter, from: date, page: 1, pageSize: 1 })
  const before = throughDay.total - result.total
  for (let i = 1; active() && i <= result.pages; i++) {
    if (i !== 1) result = await search({ ...day, page: i })
    const at = result.records.findIndex(row => row.type === type && row.id === id)
    if (at >= 0) return Math.floor((before + (i - 1) * day.pageSize + at) / filter.pageSize) + 1
  }
}
