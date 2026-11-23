import { registerMock, mockFail, okPage, paginate } from '@/shared/api/mock/registry'
import { mockDb } from '@/shared/api/mock/db'
import { requireMockUser } from '@/shared/api/mock/session'
import type { SearchItem, SearchType } from '@/modules/search/api/search.api'

const CONTEXT = 20

/** 在正文中定位关键词，截取前后各 20 字并补省略号 */
function buildMatchSnippet(text: string, q: string): string | null {
  const idx = text.toLowerCase().indexOf(q.toLowerCase())
  if (idx < 0) return null
  const start = Math.max(0, idx - CONTEXT)
  const end = Math.min(text.length, idx + q.length + CONTEXT)
  return `${start > 0 ? '…' : ''}${text.slice(start, end)}${end < text.length ? '…' : ''}`
}

export function registerSearchMock(): void {
  registerMock('GET', '/search', (_p, _b, q, cfg) => {
    requireMockUser(cfg)
    const keyword = (q.q ?? '').trim()
    const page = Number(q.page ?? 1)
    const pageSize = Number(q.pageSize ?? 10)
    const wanted = q.types === undefined ? undefined : q.types.split(',')
    if (!keyword || (q.q?.length ?? 0) > 100 || wanted?.some(type => !['diary', 'note', 'study', 'event'].includes(type))
      || !Number.isInteger(page) || page < 1 || !Number.isInteger(pageSize) || pageSize < 1 || pageSize > 100) {
      throw mockFail(cfg, 400, 40001, '搜索条件不合法')
    }
    const isRequestedType = (t: SearchType) => !wanted || wanted.includes(t)

    const items: SearchItem[] = []
    const collectMatchingRecord = (type: SearchType, id: string, title: string, date: string, content: string) => {
      if (!isRequestedType(type)) return
      const snippet = buildMatchSnippet(title, keyword) ?? buildMatchSnippet(content, keyword)
      if (!snippet) return
      items.push({ type, id, title, date, snippet })
    }

    mockDb.diaries.forEach((d) => collectMatchingRecord('diary', d.id, d.title, d.recordDate, d.content))
    mockDb.notes.forEach((n) => collectMatchingRecord('note', n.id, n.title, n.createdAt.slice(0, 10), n.contentMarkdown))
    mockDb.records.forEach((r) => collectMatchingRecord('study', r.id, r.title ?? '', r.studyDate,
      [r.content, r.understanding, r.questions].filter(Boolean).join(' ')))
    mockDb.events.forEach((e) => collectMatchingRecord('event', e.id, e.title, e.eventDate, e.description ?? ''))

    items.sort((a, b) => b.date.localeCompare(a.date) || a.type.localeCompare(b.type)
      || b.id.localeCompare(a.id, undefined, { numeric: true }))
    const result = paginate(items, page, pageSize)
    return okPage(result.records, result.page, result.pageSize, result.total)
  })
}
