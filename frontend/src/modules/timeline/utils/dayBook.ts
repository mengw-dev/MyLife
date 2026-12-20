import { ENTRY_TYPES, type DayQuery, type EntryType, type TimelineDayDetail, type TimelineEntrySummary } from '../types/timeline'
import { validDateKey } from '@/shared/utils/date'

export type DayFocus = { type: EntryType; id: string }
export const focusKey = (entry: DayFocus) => entry.type + ':' + entry.id

export function readDayFocus(type: unknown, id: unknown): DayFocus | undefined {
  if (typeof id !== 'string' || !/^[1-9]\d{0,18}$/.test(id)) return
  const kind = ENTRY_TYPES.find(candidate => candidate === type)
  if (kind) return { type: kind, id }
}

export function dayOrigin(source: unknown, back: unknown) {
  if (typeof back !== 'string' || /[#\\\x00-\x1f]/.test(back)) return
  const path = back.split('?')[0]
  if (path === '/manage/years' && source === 'review') return { path: back, label: '返回年度回顾' }
  if (path === '/manage/months' && source === 'review') return { path: back, label: '返回月度回顾' }
  if (path === '/search' && source === 'search') return { path: back, label: '返回搜索结果' }
  if (path === '/manage/library' && (source === 'diaries' || source === 'library' || source === 'catalog')) {
    return { path: back, label: source === 'catalog' ? '返回目录' : '返回记录库' }
  }
}

// 二分查找，不假设这一天有记录或满足当前筛选。
export function neighbors(dates: string[], date: string) {
  let first = 0
  let last = dates.length
  while (first < last) {
    const middle = Math.floor((first + last) / 2)
    if (dates[middle] < date) first = middle + 1
    else last = middle
  }
  return { prev: dates[first - 1], next: dates[dates[first] === date ? first + 1 : first] }
}

export function pageJump(input: string, dates: string[]) {
  if (!/^\d+$/.test(input.trim())) return
  const date = dates[Number(input) - 1]
  return date && validDateKey(date) ? date : undefined
}

type FetchPage = (date: string, query: DayQuery) => Promise<TimelineDayDetail>

// 摘要仅用作顺序、定位与懒读锚点。不分页截断同一天，也不预取其他日期的正文。
export async function daySummaries(date: string, filters: Pick<DayQuery, 'types' | 'stageId'>,
  read: FetchPage, active: () => boolean, preview?: (entries: TimelineEntrySummary[]) => void) {
  const grouped: Record<EntryType, TimelineEntrySummary[]> = { diary: [], study: [], event: [] }
  const order: EntryType[] = ['event', 'diary', 'study']
  const keys = { diary: 'diaries', study: 'studyRecords', event: 'events' } as const
  const query = { ...filters, pageSize: 100 }
  const initial = await read(date, query)
  const count = Math.max(1, ...order.map(type => initial.pagination[type].pages))
  for (let page = 1; page <= count; page++) {
    if (!active()) return []
    const batch = page === 1 ? initial : await read(date, { ...query, diaryPage: page, studyPage: page, eventPage: page })
    for (const type of order) {
      if (page <= initial.pagination[type].pages) grouped[type].push(...batch[keys[type]])
    }
    // 只先展示顺序已确定的前缀，后续批次不会插入已经读过的记录之间。
    if (page === 1 && count > 1 && preview) {
      const prefix = order.slice(0, order.findIndex(type => initial.pagination[type].pages > 1) + 1)
        .flatMap(type => grouped[type])
      if (prefix.length && prefix.every(row => row.date === date) && new Set(prefix.map(focusKey)).size === prefix.length) {
        preview(prefix)
      }
    }
  }
  const rows = order.flatMap(type => grouped[type])
  if (order.some(type => grouped[type].length !== initial.pagination[type].total)
    || new Set(rows.map(focusKey)).size !== rows.length || rows.some(row => row.date !== date)) {
    throw new Error('这一天的记录刚刚变动，请重新翻开。')
  }
  return rows
}

export function swipeStep(x: number, y: number, duration: number) {
  if (duration > 700 || Math.abs(x) < 65 || Math.abs(x) < Math.abs(y) * 2) return 0
  return x > 0 ? -1 : 1
}

// 分栏间距在最后一栏之后不占宽度。scrollWidth 为整像素，容许取整误差。
export function daySpreadCount(contentWidth: number, width: number, gap: number) {
  return width > 0 ? Math.max(1, Math.ceil((contentWidth + gap - 1) / (width + gap))) : 1
}
