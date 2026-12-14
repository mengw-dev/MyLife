import type { InternalAxiosRequestConfig } from 'axios'
import { archiveMockRecord } from './trash.mock'
import type { KnowledgeCategorySaveRequest, KnowledgeNoteSaveRequest, KnowledgeNoteUpdateRequest } from '@/modules/knowledge/api/knowledge.api'
/**
 * 知识库接口 Mock（分类树 + 笔记 CRUD + 学习记录关联）。
 */
import { registerMock, ok, mockFail, paginate } from '@/shared/api/mock/registry'
import { mockDb, nextId } from '@/shared/api/mock/db'
import { requireMockUser } from '@/shared/api/mock/session'
import type { KnowledgeCategory, KnowledgeNote } from '@/shared/types/entities'

/** 由扁平数组按 sortOrder 构建分类树（重建 children） */
function buildCategoryTree(): KnowledgeCategory[] {
  const flat = mockDb.categories.map((c) => ({ ...c, children: [] as KnowledgeCategory[] }))
  const map = new Map(flat.map((c) => [c.id, c]))
  const roots: KnowledgeCategory[] = []
  for (const c of flat) {
    if (c.parentId && map.has(c.parentId)) map.get(c.parentId)!.children.push(c)
    else roots.push(c)
  }
  const sortCategoryChildren = (arr: KnowledgeCategory[]) => {
    arr.sort((a, b) => a.sortOrder - b.sortOrder)
    arr.forEach((n) => sortCategoryChildren(n.children))
  }
  sortCategoryChildren(roots)
  return roots
}

/** candidate 是否为 root 自身或其子孙（向下递归） */
function isSelfOrDescendant(rootId: string, candidateId: string): boolean {
  if (rootId === candidateId) return true
  return mockDb.categories
    .filter((c) => c.parentId === rootId)
    .some((c) => isSelfOrDescendant(c.id, candidateId))
}

function validatedNoteFields(body: unknown, cfg: InternalAxiosRequestConfig) {
  const { title, contentMarkdown, categoryId, mediaIds } = (body ?? {}) as Partial<KnowledgeNoteSaveRequest>
  if (typeof title !== 'string' || !title.trim() || title.length > 200
    || typeof contentMarkdown !== 'string' || !contentMarkdown.trim()
    || typeof categoryId !== 'string' || !categoryId.trim()) {
    throw mockFail(cfg, 400, 40001, '请填写笔记标题、正文和分类')
  }
  const attachments = mediaIds ?? []
  if (!Array.isArray(attachments) || attachments.length > 50) {
    throw mockFail(cfg, 400, 40001, '照片最多 50 张')
  }
  if (attachments.some(id => typeof id !== 'string' || !id.trim() || Number(id) <= 0)) {
    throw mockFail(cfg, 400, 40001, '照片 ID 无效')
  }
  if (!mockDb.categories.some(category => category.id === categoryId)) {
    throw mockFail(cfg, 404, 40401, '分类不存在')
  }
  if (attachments.some(id => !mockDb.medias.some(media => media.id === id))) {
    throw mockFail(cfg, 404, 40401, '照片不存在')
  }
  return { title, contentMarkdown, categoryId, mediaIds: [...new Set(attachments)] }
}

export function registerKnowledgeMock(): void {
  // ---- 分类 ----
  registerMock('GET', '/knowledge/categories', (_p, _b, _q, cfg) => {
    requireMockUser(cfg)
    return ok(buildCategoryTree())
  })

  registerMock('POST', '/knowledge/categories', (_p, body, _q, cfg) => {
    requireMockUser(cfg)
    const { name, parentId, sortOrder } = (body ?? {}) as Partial<KnowledgeCategorySaveRequest>
    if (!name?.trim()) {
      return { status: 400, body: { code: 40001, message: '分类名称不能为空', data: null } }
    }
    const siblings = mockDb.categories.filter((c) => (c.parentId ?? null) === (parentId ?? null))
    const category: KnowledgeCategory = {
      id: nextId(),
      name: name.trim(),
      parentId: parentId ?? null,
      sortOrder: sortOrder ?? siblings.length + 1,
      children: [],
    }
    mockDb.categories.push(category)
    return ok({ id: category.id }, 201)
  })

  registerMock('PUT', '/knowledge/categories/:id', (p, body, _q, cfg) => {
    requireMockUser(cfg)
    const category = mockDb.categories.find((c) => c.id === p.id)
    if (!category) throw mockFail(cfg, 404, 40401, '分类不存在')
    const { name, parentId, sortOrder } = (body ?? {}) as Partial<KnowledgeCategorySaveRequest>
    if (parentId != null && parentId !== '' && isSelfOrDescendant(p.id, parentId)) {
      throw mockFail(cfg, 400, 40001, '父分类不能是自身或其子孙分类')
    }
    if (name !== undefined) category.name = name.trim() || category.name
    if (parentId !== undefined) category.parentId = parentId === '' ? null : parentId ?? null
    if (sortOrder !== undefined) category.sortOrder = sortOrder
    return ok(null)
  })

  registerMock('DELETE', '/knowledge/categories/:id', (p, _b, _q, cfg) => {
    requireMockUser(cfg)
    if (mockDb.categories.some((c) => c.parentId === p.id)) {
      throw mockFail(cfg, 409, 40901, '存在子分类，无法删除')
    }
    if (mockDb.notes.some((n) => n.categoryId === p.id)) {
      throw mockFail(cfg, 409, 40901, '分类下存在知识笔记，无法删除')
    }
    mockDb.categories = mockDb.categories.filter((c) => c.id !== p.id)
    return ok(null)
  })

  // ---- 笔记 ----
  registerMock('GET', '/knowledge/notes/options', (_p, _b, q, cfg) => {
    requireMockUser(cfg)
    if (q.id !== undefined && !/^[1-9][0-9]*$/.test(q.id)) throw mockFail(cfg, 400, 40001, '笔记 ID 无效')
    const keyword = (q.keyword ?? '').trim().toLowerCase()
    const rows = mockDb.notes.filter(note => (!q.id || note.id === q.id)
      && (!keyword || note.title.toLowerCase().includes(keyword) || note.contentMarkdown.toLowerCase().includes(keyword)))
      .sort((a, b) => b.updatedAt.localeCompare(a.updatedAt) || b.id.localeCompare(a.id, undefined, { numeric: true }))
      .map(({ id, title, createdAt }) => ({ id, title, createdAt }))
    return ok(paginate(rows, q, cfg))
  })

  registerMock('GET', '/knowledge/notes', (_p, _b, q, cfg) => {
    requireMockUser(cfg)
    const keyword = (q.keyword ?? '').trim().toLowerCase()
    const categoryId = q.categoryId ?? ''
    let list = [...mockDb.notes]
    if (keyword) {
      list = list.filter((n) => n.title.toLowerCase().includes(keyword) || n.contentMarkdown.toLowerCase().includes(keyword))
    }
    if (categoryId) list = list.filter((n) => n.categoryId === categoryId)
    list.sort((a, b) => b.updatedAt.localeCompare(a.updatedAt) || b.id.localeCompare(a.id, undefined, { numeric: true }))
    return ok(paginate(list.map(note => ({ ...note, version: note.version ?? 0 })), q, cfg))
  })

  registerMock('POST', '/knowledge/notes', (_p, body, _q, cfg) => {
    requireMockUser(cfg)
    const fields = validatedNoteFields(body, cfg)
    const now = new Date().toISOString()
    const note: KnowledgeNote = {
      ...fields,
      version: 0,
      id: nextId(),
      createdAt: now,
      updatedAt: now,
    }
    mockDb.notes.push(note)
    return ok({ id: note.id }, 201)
  })

  registerMock('GET', '/knowledge/notes/:id', (p, _b, _q, cfg) => {
    requireMockUser(cfg)
    const note = mockDb.notes.find((n) => n.id === p.id)
    if (!note) throw mockFail(cfg, 404, 40401, '笔记不存在')
    return ok({ ...note, version: note.version ?? 0 })
  })

  registerMock('PUT', '/knowledge/notes/:id', (p, body, _q, cfg) => {
    requireMockUser(cfg)
    const note = mockDb.notes.find((n) => n.id === p.id)
    if (!note) throw mockFail(cfg, 404, 40401, '笔记不存在')
    const { expectedVersion } = (body ?? {}) as Partial<KnowledgeNoteUpdateRequest>
    if (typeof expectedVersion !== 'number' || !Number.isSafeInteger(expectedVersion) || expectedVersion < 0) {
      throw mockFail(cfg, 400, 40001, '请重新读取笔记后再提交版本')
    }
    if (expectedVersion !== (note.version ?? 0)) {
      throw mockFail(cfg, 409, 40903, '笔记已更新，请先核对已保存版本')
    }
    Object.assign(note, validatedNoteFields(body, cfg))
    note.version = expectedVersion + 1
    note.updatedAt = new Date().toISOString()
    return ok(null)
  })

  registerMock('DELETE', '/knowledge/notes/:id', (p, _b, q, cfg) => {
    const userId = requireMockUser(cfg)
    const note = mockDb.notes.find(item => item.id === p.id)
    if (!note) throw mockFail(cfg, 404, 40401, '笔记不存在')
    archiveMockRecord(userId, { type: 'note', row: note }, cfg, q.expectedVersion)
    mockDb.notes = mockDb.notes.filter((n) => n.id !== p.id)
    return ok(null)
  })

  registerMock('GET', '/knowledge/notes/:id/study-records', (p, _b, q, cfg) => {
    requireMockUser(cfg)
    if (!mockDb.notes.some(note => note.id === p.id)) throw mockFail(cfg, 404, 40401, '笔记不存在')
    const rows = mockDb.records.filter(record => record.noteId === p.id)
      .sort((a, b) => b.studyDate.localeCompare(a.studyDate) || b.id.localeCompare(a.id, undefined, { numeric: true }))
    return ok(paginate(rows, q, cfg).records)
  })
}
