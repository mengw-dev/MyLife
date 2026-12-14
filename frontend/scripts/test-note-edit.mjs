import assert from 'node:assert/strict'
import test from 'node:test'
import axios from 'axios'
import { createServer } from 'vite'

test('Mock 笔记只接受当前版本，失败的修改保留正文、分类和照片', async t => {
  const server = await createServer({
    server: { middlewareMode: true, ws: false, watch: null },
    optimizeDeps: { noDiscovery: true, include: [] },
    appType: 'custom',
  })
  t.after(() => server.close())
  const { registerKnowledgeMock } = await server.ssrLoadModule('/src/shared/api/mock/modules/knowledge.mock.ts')
  const { mockLogin } = await server.ssrLoadModule('/src/shared/api/mock/session.ts')
  const { mockAdapter } = await server.ssrLoadModule('/src/shared/api/mock/adapter.ts')
  const database = await server.ssrLoadModule('/src/shared/api/mock/db.ts')
  registerKnowledgeMock()
  mockLogin('note-editor')
  const api = axios.create({ adapter: mockAdapter })
  const category = await api.post('/knowledge/categories', { name: '课堂' })
  const fields = { title: '笔记', contentMarkdown: '第一版', mediaIds: [], categoryId: category.data.data.id }
  const created = await api.post('/knowledge/notes', fields)
  const noteId = created.data.data.id
  const path = '/knowledge/notes/' + noteId
  const read = async () => (await api.get(path)).data.data
  // 模拟已有的无版本数据，首次打开和保存都从 0 开始。
  const storedNote = database.mockDb.notes.find(note => note.id === noteId)
  assert.ok(storedNote)
  delete storedNote.version
  assert.equal((await read()).version, 0)
  await assert.rejects(api.put(path, fields), error => error.response.data.code === 40001)
  await api.put(path, { ...fields, contentMarkdown: '已保存的正文', expectedVersion: 0 })
  const accepted = await read()
  assert.equal(accepted.version, 1)
  assert.equal(accepted.contentMarkdown, '已保存的正文')
  await assert.rejects(api.put(path, { ...fields, expectedVersion: 0 }), error =>
    error.response.status === 409 && error.response.data.code === 40903)
  await assert.rejects(api.put(path, { ...fields, expectedVersion: 1, mediaIds: ['missing'] }), error =>
    error.response.status === 404)
  assert.deepEqual(await read(), accepted)
  await api.put(path, { ...fields, expectedVersion: 1 })
  assert.equal((await read()).version, 2)
  await assert.rejects(api.delete(path, { params: { expectedVersion: 1 } }),
    error => error.response.data.code === 40903)
  assert.equal((await read()).version, 2)
  await api.delete(path, { params: { expectedVersion: 2 } })
})
