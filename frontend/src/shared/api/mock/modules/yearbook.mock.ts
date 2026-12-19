import type { Afterthought, Cover, CoverSaveRequest } from '@/modules/yearbook/api/yearbook.api'
import { todayKey } from '@/shared/utils/date'
import { mockDb } from '../db'
import { listMatchingRecords } from '../recordSearch'
import { mockFail, ok, registerMock } from '../registry'
import { requireMockUser } from '../session'

interface MockBook {
  cover: Cover
  folded: Set<string>
  notes: Map<string, Afterthought[]>
  nextNoteId: number
  attempts: Map<string, string>
}
const books = new Map<string, MockBook>()
type Config = Parameters<typeof requireMockUser>[0]
function book(cfg: Config) {
  const user = requireMockUser(cfg)
  if (!books.has(user)) books.set(user, {
    cover: { title: '岁月有迹', dedicationTitle: '', dedication: '', version: 0 }, folded: new Set(), notes: new Map(),
    nextNoteId: 1, attempts: new Map(),
  })
  return books.get(user)!
}
const entries = () => listMatchingRecords(['diary', 'study', 'event'], '')
  .sort((a, b) => b.date.localeCompare(a.date) || a.type.localeCompare(b.type)
    || a.id.localeCompare(b.id, 'en', { numeric: true }))
function find(cfg: Config, type: string, id: string) {
  const row = entries().find(r => r.type === type && r.id === id)
  if (!row) throw mockFail(cfg, 404, 40401, '记录不存在')
  return row
}
export function registerYearbookMock() {
  registerMock('GET', '/yearbook/cover', (_, _b, _q, cfg) => {
    const today = todayKey()
    const rows = entries().filter(row => row.date <= today)
    return ok({ cover: book(cfg).cover, firstYear: Number(rows.at(-1)?.date.slice(0, 4)) || null,
      lastYear: Number(rows[0]?.date.slice(0, 4)) || null })
  })
  registerMock('PUT', '/yearbook/cover', (_, data, _q, cfg) => {
    const state = book(cfg)
    const request = (data ?? {}) as Partial<CoverSaveRequest>
    const { title, dedication, expectedVersion } = request
    const dedicationTitle = request.dedicationTitle ?? state.cover.dedicationTitle
    if (typeof dedicationTitle !== 'string' || dedicationTitle.length > 48 || /[\x00-\x1f\x7f]/.test(dedicationTitle)) {
      throw mockFail(cfg, 400, 40001, '请检查扉页标题')
    }
    if (typeof title !== 'string' || typeof dedication !== 'string' || !Number.isSafeInteger(expectedVersion)) {
      throw mockFail(cfg, 400, 40001, '请检查封面内容')
    }
    if (expectedVersion !== state.cover.version) throw mockFail(cfg, 409, 40901, '封面已更新，请重新读取')
    if (!title.trim() || title.length > 24 || dedication.length > 500) throw mockFail(cfg, 400, 40001, '请检查封面内容')
    state.cover = { title: title.trim(), dedicationTitle: dedicationTitle.trim(), dedication: dedication.trim(), version: expectedVersion + 1 }
    return ok(state.cover)
  })
  registerMock('GET', '/yearbook/memories', (_, _b, q, cfg) => {
    requireMockUser(cfg)
    const today = todayKey()
    const past = [...new Set(entries().map(r => r.date).filter(d => d < today))]
    if (q.random !== 'true') return ok(past.filter(d => d.slice(5) === today.slice(5)))
    const dates = past.length > 1 ? past.filter(d => d !== q.previous) : past
    return ok(dates.length ? [dates[Math.floor(Math.random() * dates.length)]] : [])
  })
  registerMock('GET', '/yearbook/photos/:id/entries', ({ id }, _b, _q, cfg) => {
    requireMockUser(cfg)
    if (!mockDb.medias.some(m => m.id === id)) throw mockFail(cfg, 404, 40401, '照片不存在')
    const links = new Set([
      ...mockDb.diaries.filter(d => d.mediaIds?.includes(id)).map(d => 'diary' + d.id),
      ...mockDb.events.filter(e => e.mediaIds?.includes(id)).map(e => 'event' + e.id),
    ])
    return ok(entries().filter(r => links.has(r.type + r.id)).map(({ type, id, date, title }) => ({ type, id, date, title })))
  })
  registerMock('GET', '/yearbook/bookmarks', (_, _b, _q, cfg) => {
    const { folded } = book(cfg)
    return ok(entries().filter(r => folded.has(r.type + r.id)).map(({ type, id, date, title }) => ({ type, id, date, title })))
  })
  registerMock('PUT', '/yearbook/bookmarks/:type/:id', ({ type, id }, _b, q, cfg) => {
    const { folded } = book(cfg)
    find(cfg, type, id)
    if (q.folded === 'true') folded.add(type + id)
    else folded.delete(type + id)
    return ok(null)
  })
  const path = '/yearbook/diaries/:id/afterthoughts'
  registerMock('GET', path, ({ id }, _b, _q, cfg) => {
    find(cfg, 'diary', id)
    return ok(book(cfg).notes.get(id) || [])
  })
  registerMock('PUT', path + '/:key', ({ id, key }, data, _q, cfg) => {
    const state = book(cfg)
    const { notes, attempts } = state
    const text = (data as { content?: unknown } | undefined)?.content
    const content = typeof text === 'string' ? text.trim() : ''
    if (find(cfg, 'diary', id).date > todayKey() || !content || content.length > 2000) {
      throw mockFail(cfg, 400, 40001, '请检查日期与内容')
    }
    const rows = notes.get(id) || []
    const attempt = id + ':' + key
    const noteId = attempts.get(attempt)
    if (noteId) {
      const existing = rows.find(n => n.id === noteId)
      if (!existing || existing.content !== content) throw mockFail(cfg, 409, 40901, '这段后来已删除或内容已改变')
    } else {
      const next = String(state.nextNoteId++)
      attempts.set(attempt, next)
      notes.set(id, [...rows, { id: next, content, writtenOn: todayKey() }])
    }
    return ok(notes.get(id))
  })
  registerMock('DELETE', path + '/:noteId', ({ id, noteId }, _b, _q, cfg) => {
    find(cfg, 'diary', id)
    const { notes } = book(cfg)
    const rows = notes.get(id) || []
    if (!rows.some(n => n.id === noteId)) throw mockFail(cfg, 404, 40401, '这段后来不存在')
    notes.set(id, rows.filter(n => n.id !== noteId))
    return ok(null)
  })
}
