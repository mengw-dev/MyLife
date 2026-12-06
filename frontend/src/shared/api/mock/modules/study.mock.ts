import { archiveMockRecord } from './trash.mock'
import type { StudyRecordSaveRequest } from '@/modules/study/api/study.api'
import type { InternalAxiosRequestConfig } from 'axios'
import { registerMock, ok, paginate, mockFail } from '@/shared/api/mock/registry'
import { createMockRecord } from '../recordCreation'
import { mockDb, nextId } from '@/shared/api/mock/db'
import { requireMockUser } from '@/shared/api/mock/session'
import type { StudyRecord } from '@/shared/types/entities'

function notFound(cfg: InternalAxiosRequestConfig) {
  return mockFail(cfg, 404, 40401, '学习记录不存在')
}

function noteSnapshot(noteId?: string | null): string | null {
  if (!noteId) return null
  return mockDb.notes.find((n) => n.id === noteId)?.title ?? null
}

export function registerStudyMock(): void {
  registerMock('GET', '/study-records', (_p, _b, q, cfg) => {
    requireMockUser(cfg)
    const kw = (q.keyword ?? '').trim().toLowerCase()
    let list = mockDb.records.filter((r) => {
      const hit = !kw || [r.title, r.content, r.understanding, r.questions].some(field => field?.toLowerCase().includes(kw))
      return hit
        && (!q.from || r.studyDate >= q.from)
        && (!q.to || r.studyDate <= q.to)
        && (!q.noteId || r.noteId === q.noteId)
        && (!q.stageId || r.stageId === q.stageId)
    })
    list = [...list].sort((first, second) => second.studyDate.localeCompare(first.studyDate) || second.id.localeCompare(first.id, undefined, { numeric: true }))
    return ok(paginate(list.map(row => ({ ...row, version: row.version ?? 0 })), Number(q.page ?? 1), Number(q.pageSize ?? 20)))
  })

  registerMock('POST', '/study-records', (_p, body, _q, cfg) => {
    requireMockUser(cfg)
    const request = (body ?? {}) as Partial<StudyRecordSaveRequest>
    const fields = [request.title, request.content, request.understanding, request.questions,
      request.studyDate, request.stageId, request.noteId]
    return createMockRecord(cfg, 'study', fields, id => mockDb.records.some(row => row.id === id), () => {
      const now = new Date().toISOString()
      const record: StudyRecord = {
        id: nextId(),
        version: 0,
        title: request.title ?? null,
        content: request.content ?? '',
        understanding: request.understanding ?? null,
        questions: request.questions ?? null,
        studyDate: request.studyDate ?? '',
        noteId: request.noteId ?? null,
        noteTitleSnapshot: noteSnapshot(request.noteId),
        stageId: request.stageId ?? null,
        createdAt: now,
        updatedAt: now,
      }
      mockDb.records.push(record)
      return record.id
    })
  })

  registerMock('GET', '/study-records/:id', (p, _b, _q, cfg) => {
    requireMockUser(cfg)
    const record = mockDb.records.find((r) => r.id === p.id)
    if (!record) throw notFound(cfg)
    return ok({ ...record, version: record.version ?? 0 })
  })

  registerMock('PUT', '/study-records/:id', (p, body, _q, cfg) => {
    requireMockUser(cfg)
    const record = mockDb.records.find((r) => r.id === p.id)
    if (!record) throw notFound(cfg)
    const request = (body ?? {}) as Partial<StudyRecordSaveRequest>
    const version = record.version ?? 0
    if (!Number.isSafeInteger(request.expectedVersion) || request.expectedVersion! < 0) {
      throw mockFail(cfg, 400, 40001, '请提交打开记录时的版本')
    }
    if (version !== request.expectedVersion) throw mockFail(cfg, 409, 40905, '记录已更新，请核对已保存的版本')
    record.version = version + 1
    record.title = request.title ?? null
    record.content = request.content ?? record.content
    record.understanding = request.understanding ?? null
    record.questions = request.questions ?? null
    record.studyDate = request.studyDate ?? record.studyDate
    record.noteId = request.noteId ?? null
    if (record.noteId) record.noteTitleSnapshot = noteSnapshot(record.noteId)
    record.stageId = request.stageId ?? null
    record.updatedAt = new Date().toISOString()
    return ok(null)
  })

  registerMock('DELETE', '/study-records/:id', (p, _b, _q, cfg) => {
    const userId = requireMockUser(cfg)
    const record = mockDb.records.find((r) => r.id === p.id)
    if (!record) throw notFound(cfg)
    archiveMockRecord(userId, { type: 'study', row: record })
    mockDb.records = mockDb.records.filter((r) => r.id !== p.id)
    return ok(null)
  })
}