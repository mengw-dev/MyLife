import type { SearchItem, SearchType } from '@/modules/search/api/search.api'
import { mockDb } from './db'

export function listMatchingRecords(types: readonly string[], keyword: string): SearchItem[] {
  const term = keyword.trim().toLowerCase()
  const items: SearchItem[] = []

  function collect(type: SearchType, id: string, date: string, title: string | null, body: string,
    ...additionalFields: (string | null | undefined)[]) {
    if (!types.includes(type)) return
    let snippet = body.slice(0, 160)
    if (term) {
      const fields = [title, body, ...additionalFields]
      const match = fields.find(field => field?.toLowerCase().includes(term))
      if (!match) return
      const start = Math.max(0, match.toLowerCase().indexOf(term) - 24)
      snippet = match.slice(start, start + 160)
    }
    items.push({ type, id, date, title, snippet })
  }

  for (const d of mockDb.diaries) collect('diary', d.id, d.recordDate, d.title, d.content)
  for (const n of mockDb.notes) collect('note', n.id, n.createdAt.slice(0, 10), n.title, n.contentMarkdown)
  for (const r of mockDb.records) collect('study', r.id, r.studyDate, r.title ?? null, r.content, r.understanding, r.questions)
  for (const e of mockDb.events) collect('event', e.id, e.eventDate, e.title, e.description ?? '')
  return items.sort((a, b) => b.date.localeCompare(a.date) || a.type.localeCompare(b.type)
    || b.id.localeCompare(a.id, undefined, { numeric: true }))
}
