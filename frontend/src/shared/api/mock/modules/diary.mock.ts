import type { DiarySaveRequest, DiaryUpdateRequest } from '@/modules/diary/api/diary.api'
import type { InternalAxiosRequestConfig } from 'axios'
import { registerMock, ok, paginate, mockFail } from '@/shared/api/mock/registry'
import { mockDb, nextId } from '@/shared/api/mock/db'
import { requireMockUser } from '@/shared/api/mock/session'
import type { Diary } from '@/shared/types/entities'

function notFound(cfg: InternalAxiosRequestConfig) {
  return mockFail(cfg, 404, 40401, '日记不存在')
}

export function registerDiaryMock(): void {
  registerMock('GET', '/diaries', (_p, _b, q, cfg) => {
    requireMockUser(cfg)
    const kw = (q.keyword ?? '').trim().toLowerCase()
    let list = mockDb.diaries.filter((d) => {
      const hit = !kw || [d.title, d.content].some(field => field?.toLowerCase().includes(kw))
      return hit
        && (!q.from || d.recordDate >= q.from)
        && (!q.to || d.recordDate <= q.to)
        && (!q.stageId || d.stageId === q.stageId)
    })
    list = [...list].sort((first, second) => second.recordDate.localeCompare(first.recordDate) || second.id.localeCompare(first.id, undefined, { numeric: true }))
    return ok(paginate(list.map(diary => ({ ...diary, version: diary.version ?? 0 })), Number(q.page ?? 1), Number(q.pageSize ?? 20)))
  })

  registerMock('POST', '/diaries', (_p, body, _q, cfg) => {
    requireMockUser(cfg)
    const request = (body ?? {}) as Partial<DiarySaveRequest>
    const now = new Date().toISOString()
    const diary: Diary = {
      id: nextId(),
      version: 0,
      title: request.title ?? '',
      content: request.content ?? '',
      recordDate: request.recordDate ?? '',
      stageId: request.stageId ?? null,
      mediaIds: request.mediaIds ?? [],
      createdAt: now,
      updatedAt: now,
    }
    mockDb.diaries.push(diary)
    return ok({ id: diary.id }, 201)
  })

  registerMock('GET', '/diaries/:id', (p, _b, _q, cfg) => {
    requireMockUser(cfg)
    const diary = mockDb.diaries.find((d) => d.id === p.id)
    if (!diary) throw notFound(cfg)
    return ok({ ...diary, version: diary.version ?? 0 })
  })

  registerMock('PUT', '/diaries/:id', (p, body, _q, cfg) => {
    requireMockUser(cfg)
    const diary = mockDb.diaries.find((d) => d.id === p.id)
    if (!diary) throw notFound(cfg)
    const request = (body ?? {}) as Partial<DiaryUpdateRequest>
    const version = diary.version ?? 0
    if (typeof request.expectedVersion !== 'number' || !Number.isSafeInteger(request.expectedVersion) || request.expectedVersion < 0) {
      throw mockFail(cfg, 400, 40001, '请重新读取日记后再提交版本')
    }
    if (request.expectedVersion !== version) {
      throw mockFail(cfg, 409, 40902, '日记已更新，请先核对已保存版本')
    }
    diary.version = version + 1
    diary.title = request.title ?? diary.title
    diary.content = request.content ?? diary.content
    diary.recordDate = request.recordDate ?? diary.recordDate
    diary.stageId = request.stageId ?? null
    diary.mediaIds = request.mediaIds ?? []
    diary.updatedAt = new Date().toISOString()
    return ok(null)
  })

  registerMock('DELETE', '/diaries/:id', (p, _b, _q, cfg) => {
    requireMockUser(cfg)
    const diary = mockDb.diaries.find((d) => d.id === p.id)
    if (!diary) throw notFound(cfg)
    mockDb.diaries = mockDb.diaries.filter((d) => d.id !== p.id)
    return ok(null)
  })
}