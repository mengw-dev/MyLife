import type { LifeStageOrderItem, LifeStageSaveRequest, LifeStageSnapshot } from '@/modules/life-stage/api/life-stage.api'
import type { InternalAxiosRequestConfig } from 'axios'
import { registerMock, ok, mockFail } from '@/shared/api/mock/registry'
import { mockDb, nextId } from '@/shared/api/mock/db'
import { requireMockUser } from '@/shared/api/mock/session'
import type { LifeStage } from '@/shared/types/entities'

function notFound(cfg: InternalAxiosRequestConfig) {
  return mockFail(cfg, 404, 40401, '阶段不存在')
}

export function registerLifeStageMock(): void {
  // 注意：/life-stages/order 必须注册在 /life-stages/:id 之前，避免被 :id 段拦截
  registerMock('PUT', '/life-stages/order', (_p, body, _q, cfg) => {
    requireMockUser(cfg)
    const items = (body as { items?: LifeStageOrderItem[] })?.items
    if (!Array.isArray(items) || items.length === 0) {
      throw mockFail(cfg, 400, 40001, '排序项不能为空')
    }
    const orderById = new Map<string, number>()
    for (const item of items) {
      if (typeof item?.id !== 'string' || !item.id.trim() || !Number.isInteger(item.sortOrder)
        || item.sortOrder < -2147483648 || item.sortOrder > 2147483647) {
        throw mockFail(cfg, 400, 40001, '排序项无效')
      }
      if (orderById.has(item.id)) throw mockFail(cfg, 400, 40001, '排序项不能包含重复的阶段')
      orderById.set(item.id, item.sortOrder)
    }
    const affected = mockDb.stages.filter(stage => orderById.has(stage.id))
    if (affected.length !== orderById.size) throw notFound(cfg)
    const now = new Date().toISOString()
    for (const stage of affected) {
      stage.sortOrder = orderById.get(stage.id)!
      stage.updatedAt = now
    }
    return ok(null)
  })

  registerMock('GET', '/life-stages', (_p, _b, _q, cfg) => {
    requireMockUser(cfg)
    const list = [...mockDb.stages].sort((first, second) => first.sortOrder - second.sortOrder)
    return ok(list)
  })

  registerMock('POST', '/life-stages', (_p, body, _q, cfg) => {
    requireMockUser(cfg)
    const request = (body ?? {}) as Partial<LifeStageSaveRequest>
    const now = new Date().toISOString()
    const maxOrder = mockDb.stages.reduce((m, s) => Math.max(m, s.sortOrder), 0)
    const stage: LifeStage = {
      id: nextId(),
      name: request.name ?? '',
      startDate: request.startDate ?? '',
      endDate: request.endDate ?? null,
      description: request.description ?? null,
      coverMediaId: request.coverMediaId ?? null,
      sortOrder: request.sortOrder ?? maxOrder + 1,
      mediaIds: [],
      createdAt: now,
      updatedAt: now,
    }
    mockDb.stages.push(stage)
    return ok({ id: stage.id }, 201)
  })

  registerMock('GET', '/life-stages/:id', (p, _b, _q, cfg) => {
    requireMockUser(cfg)
    const stage = mockDb.stages.find((s) => s.id === p.id)
    if (!stage) throw notFound(cfg)
    return ok(stage)
  })

  registerMock('PUT', '/life-stages/:id', (p, body, _q, cfg) => {
    requireMockUser(cfg)
    const stage = mockDb.stages.find((s) => s.id === p.id)
    if (!stage) throw notFound(cfg)
    const request = (body ?? {}) as Partial<LifeStageSaveRequest>
    const expected = (body as { expected?: LifeStageSnapshot } | null)?.expected
    if (expected && (expected.name !== stage.name || expected.startDate !== stage.startDate
      || (expected.endDate ?? null) !== (stage.endDate ?? null)
      || (expected.description ?? null) !== (stage.description ?? null)
      || (expected.coverMediaId ?? null) !== (stage.coverMediaId ?? null)
      || expected.sortOrder !== stage.sortOrder)) {
      throw mockFail(cfg, 409, 40901, '阶段已在另一处修改，请保留当前输入并重新读取后核对')
    }
    stage.name = request.name ?? stage.name
    stage.startDate = request.startDate ?? stage.startDate
    stage.endDate = request.endDate ?? null
    stage.description = request.description ?? null
    stage.coverMediaId = request.coverMediaId ?? null
    if (typeof request.sortOrder === 'number') stage.sortOrder = request.sortOrder
    stage.updatedAt = new Date().toISOString()
    return ok(null)
  })

  registerMock('PUT', '/life-stages/:id/media', (p, body, _q, cfg) => {
    requireMockUser(cfg)
    const stage = mockDb.stages.find((s) => s.id === p.id)
    if (!stage) throw notFound(cfg)
    const ids = (body as { mediaIds?: unknown } | null)?.mediaIds
    if (!Array.isArray(ids) || ids.length > 50 || ids.some(id => typeof id !== 'string' || !id)) {
      throw mockFail(cfg, 400, 40001, '请提供最多 50 张阶段照片，清空请传空数组')
    }
    if (ids.some(id => !mockDb.medias.some(media => media.id === id))) {
      throw mockFail(cfg, 404, 40401, '照片不存在')
    }
    stage.mediaIds = [...new Set(ids)]
    stage.updatedAt = new Date().toISOString()
    return ok(null)
  })

  registerMock('DELETE', '/life-stages/:id', (p, _b, _q, cfg) => {
    requireMockUser(cfg)
    const stage = mockDb.stages.find((s) => s.id === p.id)
    if (!stage) throw notFound(cfg)
    mockDb.stages = mockDb.stages.filter((s) => s.id !== p.id)
    // 删除规则：关联的日记/学习/事件保留，stageId 置空
    mockDb.diaries.forEach((d) => { if (d.stageId === p.id) d.stageId = null })
    mockDb.records.forEach((r) => { if (r.stageId === p.id) r.stageId = null })
    mockDb.events.forEach((e) => { if (e.stageId === p.id) e.stageId = null })
    return ok(null)
  })
}
