import { registerMock, ok, mockFail } from '@/shared/api/mock/registry'
import { mockDb } from '@/shared/api/mock/db'
import { requireMockUser } from '@/shared/api/mock/session'
import { validDateKey } from '@/shared/utils/date'
import type { ExportRequest, ExportSection } from '@/modules/data-management/api/data.api'

const names: Record<ExportSection, string> = {
  diaries: '日记',
  studyRecords: '学习记录',
  events: '重要事件',
  yearProfiles: '年度回顾',
  monthProfiles: '月度回顾',
  knowledge: '知识笔记',
  stages: '人生阶段',
}

function findCategoryIds(rootId: string) {
  const ids = new Set([rootId])
  const pending = [rootId]
  while (pending.length) {
    const parentId = pending.shift()
    for (const category of mockDb.categories) {
      if (category.parentId !== parentId || ids.has(category.id)) continue
      ids.add(category.id)
      pending.push(category.id)
    }
  }
  return ids
}

function selectRecords({ include, from, to, categoryId }: ExportRequest, userId: string) {
  const inRange = (date: string) => (!from || date >= from) && (!to || date <= to)
  const categoryIds = categoryId ? findCategoryIds(categoryId) : undefined
  const collections = {
    diaries: () => mockDb.diaries.filter(row => inRange(row.recordDate)),
    studyRecords: () => mockDb.records.filter(row => inRange(row.studyDate)),
    events: () => mockDb.events.filter(row => inRange(row.eventDate)),
    yearProfiles: () => mockDb.yearProfiles.filter(row =>
      (!from || row.year >= Number(from.slice(0, 4))) && (!to || row.year <= Number(to.slice(0, 4)))),
    monthProfiles: () => mockDb.monthProfiles.filter(row => {
      const month = String(row.year) + '-' + String(row.month).padStart(2, '0')
      return row.userId === userId && (!from || month >= from.slice(0, 7)) && (!to || month <= to.slice(0, 7))
    }).map(({ userId: _owner, ...profile }) => profile),
    knowledge: () => mockDb.notes.filter(row =>
      inRange(row.createdAt.slice(0, 10)) && (!categoryIds || categoryIds.has(row.categoryId))),
    stages: () => mockDb.stages.filter(row => (!to || row.startDate <= to) && (!from || !row.endDate || row.endDate >= from)),
  }
  return include.map(section => [section, collections[section]()] as const)
}

function writeMarkdown(sections: ReturnType<typeof selectRecords>, { from, to, categoryId }: ExportRequest) {
  const fields = [
    '# MyLife 记录',
    from && '**开始日期** ' + from,
    to && '**结束日期** ' + to,
    categoryId && '**知识分类 ID** ' + categoryId,
    '不含媒体原文件。',
  ].filter(Boolean)
  for (const [section, records] of sections) {
    fields.push('## ' + names[section])
    for (const record of records) {
      const date = 'recordDate' in record ? record.recordDate : 'studyDate' in record ? record.studyDate
        : 'eventDate' in record ? record.eventDate : 'month' in record ? String(record.year) + '-' + String(record.month).padStart(2, '0')
        : 'year' in record ? record.year
        : 'startDate' in record ? record.startDate : record.createdAt.slice(0, 10)
      const title = 'name' in record ? record.name : record.title ?? names[section]
      fields.push('### ' + date + ' · ' + title.replace(/\s+/g, ' '))
      if ('stageId' in record && record.stageId) fields.push('**人生阶段 ID** ' + record.stageId)
      if ('noteTitleSnapshot' in record && record.noteTitleSnapshot) fields.push('**关联笔记** ' + record.noteTitleSnapshot)
      if ('diaryId' in record && record.diaryId) fields.push('**关联日记 ID** ' + record.diaryId)
      if ('categoryId' in record) fields.push('**知识分类 ID** ' + record.categoryId)
      if ('endDate' in record && record.endDate) fields.push('**结束日期** ' + record.endDate)
      const text = 'content' in record ? record.content : 'contentMarkdown' in record ? record.contentMarkdown
        : 'description' in record ? record.description : record.summary
      if (text) fields.push(text)
      if ('understanding' in record && record.understanding) fields.push('**我的理解** ' + record.understanding)
      if ('questions' in record && record.questions) fields.push('**还想弄明白** ' + record.questions)
    }
  }
  return fields.join('\n\n') + '\n'
}

export function registerDataMock(): void {
  registerMock('POST', '/exports/archive', (_p, _b, _q, cfg) => {
    requireMockUser(cfg)
    throw mockFail(cfg, 501, 50101, '完整 ZIP 需要真实后端')
  })
  registerMock('POST', '/exports', (_p, body, _q, cfg) => {
    const userId = requireMockUser(cfg)
    const request = (body ?? {}) as ExportRequest
    const { include, format, from, to, categoryId } = request
    if (!['json', 'markdown'].includes(format)
      || !Array.isArray(include) || !include.length || new Set(include).size !== include.length
      || include.some(section => !Object.hasOwn(names, section))
      || Object.keys(request).some(key => !['include', 'format', 'from', 'to', 'categoryId'].includes(key))
      || (from != null && (typeof from !== 'string' || !validDateKey(from)))
      || (to != null && (typeof to !== 'string' || !validDateKey(to)))
      || (from && to && from > to)
      || (categoryId !== undefined && (typeof categoryId !== 'string' || !/^[1-9]\d{0,18}$/.test(categoryId)
        || !include.includes('knowledge')))) {
      throw mockFail(cfg, 400, 40001, '请选择有效的导出格式和范围')
    }
    if (categoryId && !mockDb.categories.some(category => category.id === categoryId)) {
      throw mockFail(cfg, 404, 40401, '知识分类不存在')
    }
    const sections = selectRecords(request, userId)
    const content = format === 'markdown' ? writeMarkdown(sections, request) : JSON.stringify({
      schemaVersion: 1,
      exportedAt: new Date().toISOString(),
      scope: include,
      from: from ?? undefined,
      to: to ?? undefined,
      categoryId,
      limitations: ['不含媒体原文件，不可作为完整备份'],
      ...Object.fromEntries(sections),
    }, null, 2)
    const sizeBytes = new TextEncoder().encode(content).length
    if (sizeBytes > 16 * 1024 * 1024 || sections.reduce((count, [, rows]) => count + rows.length, 0) > 5000) {
      throw mockFail(cfg, 413, 41301, '导出超过 5000 条或 16 MiB，请缩小导出范围')
    }
    return ok({ fileName: format === 'markdown' ? 'mylife-export.md' : 'mylife-export.json', sizeBytes, content })
  })
}
