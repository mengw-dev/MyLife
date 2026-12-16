import { archiveMockRecord } from './trash.mock'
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
    return ok(paginate(list.map(diary => ({ ...diary, version: diary.version ?? 0 })), q, cfg))
  })

  registerMock('POST', '/diaries', async (_p, body, _q, cfg) => {
    const userId = requireMockUser(cfg)
    const db = mockDb
    const request = (body ?? {}) as Partial<DiarySaveRequest>
    const key = cfg.headers.get('Idempotency-Key')
    let requestHash = ''
    const receiptKey = userId + ':' + key
    if (key != null) {
      if (typeof key !== 'string' || !/^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/.test(key)) {
        throw mockFail(cfg, 400, 40001, '创建请求标识须为小写 UUID')
      }
      const fields = [request.title, request.content, request.recordDate, request.weatherCode ?? null, request.stageId ?? null, [...new Set(request.mediaIds)]]
      const digest = await crypto.subtle.digest('SHA-256', new TextEncoder().encode(JSON.stringify(fields)))
      requestHash = Array.from(new Uint8Array(digest), byte => byte.toString(16).padStart(2, '0')).join('')
      const receipt = db.diaryCreationReceipts.get(receiptKey)
      if (receipt) {
        if (receipt.requestHash !== requestHash) throw mockFail(cfg, 409, 40904, '该创建标识已用于不同内容')
        if (!db.diaries.some(diary => diary.id === receipt.diaryId)) throw mockFail(cfg, 409, 40904, '本次创建的日记已删除')
        return ok({ id: receipt.diaryId }, 201)
      }
    }
    const now = new Date().toISOString()
    const diary: Diary = {
      id: nextId(),
      version: 0,
      title: request.title ?? '',
      content: request.content ?? '',
      recordDate: request.recordDate ?? '',
      weatherCode: request.weatherCode ?? null,
      stageId: request.stageId ?? null,
      mediaIds: request.mediaIds ?? [],
      createdAt: now,
      updatedAt: now,
    }
    db.diaries.push(diary)
    if (key != null) db.diaryCreationReceipts.set(receiptKey, { diaryId: diary.id, requestHash })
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
    diary.weatherCode = request.weatherCode ?? null
    diary.stageId = request.stageId ?? null
    diary.mediaIds = request.mediaIds ?? []
    if (request.removeIllustration) diary.illustrationId = null
    diary.updatedAt = new Date().toISOString()
    return ok(null)
  })

  registerMock('DELETE', '/diaries/:id', (p, _b, q, cfg) => {
    const userId = requireMockUser(cfg)
    const diary = mockDb.diaries.find((d) => d.id === p.id)
    if (!diary) throw notFound(cfg)
    archiveMockRecord(userId, { type: 'diary', row: diary }, cfg, q.expectedVersion)
    mockDb.diaries = mockDb.diaries.filter((d) => d.id !== p.id)
    return ok(null)
  })
}
