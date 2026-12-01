import { registerMock, ok, mockFail } from '@/shared/api/mock/registry'
import { mockDb } from '@/shared/api/mock/db'
import { requireMockUser } from '@/shared/api/mock/session'
import type { ExportRequest } from '@/modules/data-management/api/data.api'

const textSize = (s: string) => new TextEncoder().encode(s).length

/** 依据 include 项挑选对应集合（与后端 §13.1 的四类范围一致） */
function serialize(include: string[]): Record<string, unknown> {
  const out: Record<string, unknown> = {}
  if (include.includes('diaries')) out.diaries = mockDb.diaries
  if (include.includes('studyRecords')) out.studyRecords = mockDb.records
  if (include.includes('events')) out.events = mockDb.events
  if (include.includes('yearProfiles')) out.yearProfiles = mockDb.yearProfiles
  return out
}

export function registerDataMock(): void {
  registerMock('POST', '/exports/archive', (_p, _b, _q, cfg) => {
    requireMockUser(cfg)
    throw mockFail(cfg, 501, 50101, '完整 ZIP 需要真实后端')
  })
  registerMock('POST', '/exports', (_p, body, _q, cfg) => {
    requireMockUser(cfg)
    const { include = [] } = (body ?? {}) as ExportRequest
    const content = JSON.stringify({
      schemaVersion: 1,
      exportedAt: new Date().toISOString(),
      scope: include,
      limitations: ['不含媒体原文件，不可作为完整备份'],
      ...serialize(include),
    }, null, 2)
    return ok({ fileName: 'myLife-export.json', sizeBytes: textSize(content), content })
  })
}
