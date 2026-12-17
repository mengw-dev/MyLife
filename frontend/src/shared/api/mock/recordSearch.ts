import type { SearchItem, SearchType } from '@/modules/search/api/search.api'
import { mockDb } from './db'

interface RecordSearchScope {
  stageId?: string
  from?: string
  to?: string
}

export function listMatchingRecords(types: readonly string[], keyword: string, scope: RecordSearchScope = {}): SearchItem[] {
  const term = keyword.trim().toLowerCase()
  const items: SearchItem[] = []

  function collect(type: SearchType, id: string, date: string, title: string | null, body: string, stageId?: string | null, coverMediaId?: string,
    illustrationId?: string | null, ...additionalFields: (string | null | undefined)[]) {
    if (!types.includes(type) || (scope.stageId && scope.stageId !== stageId)
      || (scope.from && date < scope.from) || (scope.to && date > scope.to)) return
    let snippet = body.slice(0, 160)
    if (term) {
      const fields = [title, body, ...additionalFields]
      const match = fields.find(field => field?.toLowerCase().includes(term))
      if (!match) return
      const start = Math.max(0, match.toLowerCase().indexOf(term) - 24)
      snippet = match.slice(start, start + 160)
    }
    items.push({ type, id, date, title, snippet, coverMediaId: coverMediaId ?? null, ...(illustrationId ? { illustrationId } : {}) })
  }

  for (const d of mockDb.diaries) collect('diary', d.id, d.recordDate, d.title, d.content, d.stageId, d.mediaIds?.[0], d.illustrationId)
  for (const n of mockDb.notes) collect('note', n.id, n.createdAt.slice(0, 10), n.title, n.contentMarkdown)
  for (const r of mockDb.records) collect('study', r.id, r.studyDate, r.title ?? null, r.content, r.stageId, undefined, undefined, r.understanding, r.questions)
  for (const e of mockDb.events) collect('event', e.id, e.eventDate, e.title, e.description ?? '', e.stageId, e.mediaIds?.[0])
  for (const m of mockDb.medias) collect('media', m.id, m.takenDate || m.createdAt.slice(0, 10), m.originalName, m.description ?? '', null, m.id)
  return items.sort((a, b) => b.date.localeCompare(a.date) || a.type.localeCompare(b.type)
    || b.id.localeCompare(a.id, undefined, { numeric: true }))
}
