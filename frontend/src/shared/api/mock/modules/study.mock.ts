import type { StudyRecordSaveRequest } from '@/modules/study/api/study.api'
import type { InternalAxiosRequestConfig } from 'axios'
import { registerMock, ok, paginate, mockFail } from '@/shared/api/mock/registry'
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
    return ok(paginate(list, Number(q.page ?? 1), Number(q.pageSize ?? 20)))
  })

  registerMock('POST', '/study-records', (_p, body, _q, cfg) => {
    requireMockUser(cfg)
    const request = (body ?? {}) as Partial<StudyRecordSaveRequest>
    const now = new Date().toISOString()
    const record: StudyRecord = {
      id: nextId(),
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
    return ok({ id: record.id }, 201)
  })

  registerMock('GET', '/study-records/:id', (p, _b, _q, cfg) => {
    requireMockUser(cfg)
    const record = mockDb.records.find((r) => r.id === p.id)
    if (!record) throw notFound(cfg)
    return ok(record)
  })

  registerMock('PUT', '/study-records/:id', (p, body, _q, cfg) => {
    requireMockUser(cfg)
    const record = mockDb.records.find((r) => r.id === p.id)
    if (!record) throw notFound(cfg)
    const request = (body ?? {}) as Partial<StudyRecordSaveRequest>
    record.title = request.title ?? record.title
    record.content = request.content ?? record.content
    record.understanding = request.understanding ?? null
    record.questions = request.questions ?? null
    record.studyDate = request.studyDate ?? record.studyDate
    record.noteId = request.noteId ?? null
    record.noteTitleSnapshot = noteSnapshot(request.noteId)
    record.stageId = request.stageId ?? null
    record.updatedAt = new Date().toISOString()
    return ok(null)
  })

  registerMock('DELETE', '/study-records/:id', (p, _b, _q, cfg) => {
    requireMockUser(cfg)
    const record = mockDb.records.find((r) => r.id === p.id)
    if (!record) throw notFound(cfg)
    mockDb.records = mockDb.records.filter((r) => r.id !== p.id)
    return ok(null)
  })
}