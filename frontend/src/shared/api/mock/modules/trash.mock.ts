import type { InternalAxiosRequestConfig } from 'axios'
import type { DeletedRecord } from '@/modules/trash/api/deleted-record.api'
import type { Diary, ImportantEvent, KnowledgeNote, StudyRecord } from '@/shared/types/entities'
import { mockDb, nextId } from '../db'
import { mockFail, ok, paginate, registerMock } from '../registry'
import { requireMockUser } from '../session'

type Snapshot = { type: 'diary'; row: Diary } | { type: 'event'; row: ImportantEvent }
  | { type: 'study'; row: StudyRecord } | { type: 'note'; row: KnowledgeNote }
interface Entry {
  summary: DeletedRecord
  snapshot: Snapshot
  references: Map<string, number>
}
const byAccount = new Map<string, Entry[]>()
const retention = 30 * 24 * 60 * 60 * 1000

export function clearDeletedRecords(userId: string) {
  byAccount.delete(userId)
}
function available(userId: string) {
  const rows = (byAccount.get(userId) ?? []).filter(row => Date.parse(row.summary.expiresAt) > Date.now())
  byAccount.set(userId, rows)
  return rows
}
export function archiveMockRecord(
  userId: string, snapshot: Snapshot, config: InternalAxiosRequestConfig, expectedVersion?: string,
) {
  if (expectedVersion !== undefined) {
    if (!/^\d+$/.test(expectedVersion) || !Number.isSafeInteger(Number(expectedVersion))) {
      throw mockFail(config, 400, 40001, '记录版本无效')
    }
    if (Number(expectedVersion) !== (snapshot.row.version ?? 0)) {
      const code = { diary: 40902, note: 40903, event: 40905, study: 40905 }[snapshot.type]
      throw mockFail(config, 409, code, '记录已更新，请核对后再删除')
    }
  }
  const now = Date.now()
  const references = new Map<string, number>()
  if (snapshot.type === 'diary') {
    for (const event of mockDb.events) {
      if (event.diaryId !== snapshot.row.id) continue
      references.set(event.id, event.version ?? 0)
      event.diaryId = null
    }
  } else if (snapshot.type === 'note') {
    for (const record of mockDb.records) {
      if (record.noteId !== snapshot.row.id) continue
      references.set(record.id, record.version ?? 0)
      record.noteId = null
    }
  }
  const entries = available(userId)
  const saved = structuredClone(snapshot)
  if (saved.type === 'event' || saved.type === 'study') {
    const parentType = saved.type === 'event' ? 'diary' : 'note'
    const parent = entries.find(entry => entry.snapshot.type === parentType
      && entry.references.get(saved.row.id) === (saved.row.version ?? 0))
    if (saved.type === 'event') saved.row.diaryId ??= parent?.snapshot.row.id ?? null
    else saved.row.noteId ??= parent?.snapshot.row.id ?? null
  }
  entries.unshift({
    snapshot: saved, references,
    summary: { id: nextId(), recordType: snapshot.type, title: snapshot.row.title,
      deletedAt: new Date(now).toISOString(), expiresAt: new Date(now + retention).toISOString() },
  })
}
function restore({ snapshot, references }: Entry, remaining: Entry[]) {
  const row = snapshot.row
  const now = new Date().toISOString()
  row.version = (row.version ?? 0) + 1
  row.updatedAt = now
  const result = { missingMediaCount: 0, categoryChanged: false }
  if ('mediaIds' in row) {
    const previous = row.mediaIds.length
    row.mediaIds = row.mediaIds.filter(id => mockDb.medias.some(media => media.id === id))
    result.missingMediaCount = previous - row.mediaIds.length
  }
  if ('stageId' in row && !mockDb.stages.some(stage => stage.id === row.stageId)) row.stageId = null
  switch (snapshot.type) {
    case 'diary':
      mockDb.diaries.push(snapshot.row)
      for (const event of mockDb.events) {
        if (event.diaryId === null && references.get(event.id) === (event.version ?? 0)) {
          event.diaryId = row.id
          event.version = (event.version ?? 0) + 1
          event.updatedAt = now
        }
      }
      break
    case 'event':
      if (!mockDb.diaries.some(diary => diary.id === snapshot.row.diaryId)) {
        const parent = remaining.find(entry => entry.snapshot.type === 'diary' && entry.snapshot.row.id === snapshot.row.diaryId)
        parent?.references.set(row.id, row.version)
        snapshot.row.diaryId = null
      }
      mockDb.events.push(snapshot.row)
      break
    case 'study':
      if (!mockDb.notes.some(note => note.id === snapshot.row.noteId)) {
        const parent = remaining.find(entry => entry.snapshot.type === 'note' && entry.snapshot.row.id === snapshot.row.noteId)
        parent?.references.set(row.id, row.version)
        snapshot.row.noteId = null
      }
      mockDb.records.push(snapshot.row)
      break
    case 'note': {
      if (!mockDb.categories.some(category => category.id === snapshot.row.categoryId)) {
        let category = mockDb.categories.find(item => item.parentId === null && item.name === '已恢复笔记')
        if (!category) {
          category = { id: nextId(), name: '已恢复笔记', parentId: null, sortOrder: 0, children: [] }
          mockDb.categories.push(category)
        }
        snapshot.row.categoryId = category.id
        result.categoryChanged = true
      }
      mockDb.notes.push(snapshot.row)
      for (const record of mockDb.records) {
        if (record.noteId === null && references.get(record.id) === (record.version ?? 0)) {
          record.noteId = row.id
          record.version = (record.version ?? 0) + 1
          record.updatedAt = now
        }
      }
      break
    }
  }
  return result
}

function takeRecord(id: string, config: InternalAxiosRequestConfig) {
  const rows = available(requireMockUser(config))
  const index = rows.findIndex(row => row.summary.id === id)
  if (index < 0) throw mockFail(config, 404, 40401, '已删除记录不存在或已过期')
  return rows.splice(index, 1)[0]!
}
export function registerTrashMock() {
  registerMock('GET', '/deleted-records', (_p, _b, q, config) => {
    const rows = available(requireMockUser(config))
    return ok(paginate(rows.map(row => row.summary), q, config))
  })
  registerMock('POST', '/deleted-records/:id/restore', (p, _b, _q, config) => {
    return ok(restore(takeRecord(p.id!, config), available(requireMockUser(config))))
  })
  registerMock('DELETE', '/deleted-records/:id', (p, _b, _q, config) => {
    takeRecord(p.id!, config)
    return ok(null)
  })
}
