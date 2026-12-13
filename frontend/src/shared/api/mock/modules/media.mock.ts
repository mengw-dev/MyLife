import type { MediaMetadataUpdateRequest, MockMediaUploadRequest } from '@/modules/media/api/media.api'
import { registerMock, ok, paginate, mockFail } from '@/shared/api/mock/registry'
import { mockDb, nextId } from '@/shared/api/mock/db'
import { requireMockUser } from '@/shared/api/mock/session'
import { validDateKey } from '@/shared/utils/date'
import type { MediaFile } from '@/shared/types/entities'

export function registerMediaMock(): void {
  registerMock('GET', '/media', (_p, _b, q, cfg) => {
    requireMockUser(cfg)
    const term = String(q.q ?? '').trim().toLowerCase()
    const sorted = mockDb.medias
      .filter(media => q.ownedOnly !== 'true' || !media.templatePhoto)
      .filter(media => !term
        || media.originalName.toLowerCase().includes(term)
        || (media.description ?? '').toLowerCase().includes(term))
      .sort((a, b) => b.createdAt.localeCompare(a.createdAt))
    return ok(paginate(sorted.map(media => ({ ...media, takenDate: media.takenDate ?? null })), q, cfg))
  })

  registerMock('GET', '/media/:id', (p, _b, _q, cfg) => {
    requireMockUser(cfg)
    const media = mockDb.medias.find((m) => m.id === p.id)
    if (!media) throw mockFail(cfg, 404, 40401, '照片不存在')
    return ok({ ...media, takenDate: media.takenDate ?? null })
  })

  registerMock('PUT', '/media/:id', (p, body, _q, cfg) => {
    requireMockUser(cfg)
    const media = mockDb.medias.find((m) => m.id === p.id)
    if (!media) throw mockFail(cfg, 404, 40401, '照片不存在')
    const { description, takenDate, expected } = (body ?? {}) as Partial<MediaMetadataUpdateRequest>
    if (description != null && (typeof description !== 'string' || description.length > 500)) {
      throw mockFail(cfg, 400, 40001, '照片描述最长 500 字')
    }
    if (takenDate != null && (typeof takenDate !== 'string' || !validDateKey(takenDate))) {
      throw mockFail(cfg, 400, 40001, '日期范围无效')
    }
    if (expected != null && (typeof expected !== 'object'
      || !Object.hasOwn(expected, 'description') || !Object.hasOwn(expected, 'takenDate')
      || (expected.description !== null && (typeof expected.description !== 'string' || expected.description.length > 500))
      || (expected.takenDate !== null && (typeof expected.takenDate !== 'string' || !validDateKey(expected.takenDate))))) {
      throw mockFail(cfg, 400, 40001, '照片资料快照无效')
    }
    if (expected && ((media.description ?? null) !== expected.description || (media.takenDate ?? null) !== expected.takenDate)) {
      throw mockFail(cfg, 409, 40901, '照片资料已更新，请核对后再保存')
    }
    if (takenDate !== undefined) media.takenDate = takenDate
    media.description = description?.trim() || null
    return ok({ ...media, takenDate: media.takenDate ?? null })
  })

  registerMock('POST', '/media', (_p, body, _q, cfg) => {
    requireMockUser(cfg)
    const request = (body ?? {}) as Partial<MockMediaUploadRequest>
    const { originalName, mimeType, sizeBytes, description, takenDate } = request
    if (!originalName) {
      return { status: 400, body: { code: 40001, message: '缺少文件名', data: null } }
    }
    if (takenDate != null && (typeof takenDate !== 'string' || !validDateKey(takenDate))) {
      throw mockFail(cfg, 400, 40001, '日期范围无效')
    }
    const media: MediaFile = {
      id: nextId(),
      originalName,
      mimeType: mimeType ?? 'application/octet-stream',
      sizeBytes: Number(sizeBytes ?? 0),
      description: description ?? null,
      takenDate: takenDate ?? null,
      width: null,
      height: null,
      createdAt: new Date().toISOString(),
      templatePhoto: false,
    }
    mockDb.medias.push(media)
    return ok(media, 201)
  })

  registerMock('DELETE', '/media/:id', (p, _b, _q, cfg) => {
    requireMockUser(cfg)
    const id = p.id
    if (!mockDb.medias.some((m) => m.id === id)) {
      throw mockFail(cfg, 404, 40401, '照片不存在')
    }
    const referenced =
      mockDb.diaries.some((d) => d.mediaIds.includes(id)) ||
      mockDb.notes.some((n) => n.mediaIds.includes(id)) ||
      mockDb.events.some((e) => e.mediaIds.includes(id)) ||
      mockDb.stages.some((s) => s.coverMediaId === id || s.mediaIds?.includes(id)) ||
      mockDb.yearProfiles.some((y) => y.coverMediaId === id) ||
      mockDb.monthProfiles.some(profile => profile.coverMediaId === id)
    if (referenced) {
      throw mockFail(cfg, 409, 40901, '照片仍被引用，无法删除')
    }
    mockDb.medias = mockDb.medias.filter((m) => m.id !== id)
    return ok(null)
  })
}
