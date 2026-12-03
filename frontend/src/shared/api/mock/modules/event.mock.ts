import { archiveMockRecord } from './trash.mock'
import type { EventSaveRequest } from '@/modules/event/api/event.api'
import type { InternalAxiosRequestConfig } from 'axios'
import { registerMock, ok, paginate, mockFail } from '@/shared/api/mock/registry'
import { createMockRecord } from '../recordCreation'
import { mockDb, nextId } from '@/shared/api/mock/db'
import { requireMockUser } from '@/shared/api/mock/session'
import type { ImportantEvent } from '@/shared/types/entities'

function notFound(cfg: InternalAxiosRequestConfig) {
  return mockFail(cfg, 404, 40401, '事件不存在')
}

export function registerEventMock(): void {
  registerMock('GET', '/events', (_p, _b, q, cfg) => {
    requireMockUser(cfg)
    const matchingEvents = mockDb.events.filter((event) =>
      (!q.from || event.eventDate >= q.from)
      && (!q.to || event.eventDate <= q.to)
      && (!q.stageId || event.stageId === q.stageId)
    )
    matchingEvents.sort((first, second) =>
      second.eventDate.localeCompare(first.eventDate)
      || second.id.localeCompare(first.id, undefined, { numeric: true })
    )
    return ok(paginate(matchingEvents.map(row => ({ ...row, version: row.version ?? 0 })), Number(q.page ?? 1), Number(q.pageSize ?? 20)))
  })

  registerMock('POST', '/events', (_p, body, _q, cfg) => {
    requireMockUser(cfg)
    const request = (body ?? {}) as Partial<EventSaveRequest>
    const fields = [request.title, request.description, request.eventDate, request.stageId,
      request.diaryId, [...new Set(request.mediaIds)]]
    return createMockRecord(cfg, 'event', fields, id => mockDb.events.some(row => row.id === id), () => {
      const now = new Date().toISOString()
      const event: ImportantEvent = {
        id: nextId(),
        version: 0,
        title: request.title ?? '',
        eventDate: request.eventDate ?? '',
        description: request.description ?? null,
        stageId: request.stageId ?? null,
        diaryId: request.diaryId ?? null,
        mediaIds: request.mediaIds ?? [],
        createdAt: now,
        updatedAt: now,
      }
      mockDb.events.push(event)
      return event.id
    })
  })

  registerMock('GET', '/events/:id', (p, _b, _q, cfg) => {
    requireMockUser(cfg)
    const event = mockDb.events.find((e) => e.id === p.id)
    if (!event) throw notFound(cfg)
    return ok({ ...event, version: event.version ?? 0 })
  })

  registerMock('PUT', '/events/:id', (p, body, _q, cfg) => {
    requireMockUser(cfg)
    const event = mockDb.events.find((e) => e.id === p.id)
    if (!event) throw notFound(cfg)
    const request = (body ?? {}) as Partial<EventSaveRequest>
    const version = event.version ?? 0
    if (!Number.isSafeInteger(request.expectedVersion) || request.expectedVersion! < 0) {
      throw mockFail(cfg, 400, 40001, '请提交打开记录时的版本')
    }
    if (version !== request.expectedVersion) throw mockFail(cfg, 409, 40905, '记录已更新，请核对已保存的版本')
    event.version = version + 1
    event.title = request.title ?? event.title
    event.eventDate = request.eventDate ?? event.eventDate
    event.description = request.description ?? null
    event.stageId = request.stageId ?? null
    event.diaryId = request.diaryId ?? null
    event.mediaIds = request.mediaIds ?? []
    event.updatedAt = new Date().toISOString()
    return ok(null)
  })

  registerMock('DELETE', '/events/:id', (p, _b, _q, cfg) => {
    const userId = requireMockUser(cfg)
    const event = mockDb.events.find((e) => e.id === p.id)
    if (!event) throw notFound(cfg)
    archiveMockRecord(userId, { type: 'event', row: event })
    mockDb.events = mockDb.events.filter((e) => e.id !== p.id)
    return ok(null)
  })
}