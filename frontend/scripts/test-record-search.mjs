import assert from 'node:assert/strict'
import { after, before, test } from 'node:test'
import { createServer } from 'vite'
import axios from 'axios'

let server
let listMatchingRecords
let paginate
let readPageNumber

before(async () => {
  server = await createServer({
    configFile: 'vite.config.ts',
    server: { middlewareMode: true, ws: false, watch: null },
    appType: 'custom',
    optimizeDeps: { noDiscovery: true, include: [] },
  })
  ;({ listMatchingRecords } = await server.ssrLoadModule('/src/shared/api/mock/recordSearch.ts'))
  ;({ paginate } = await server.ssrLoadModule('/src/shared/api/mock/registry.ts'))
  ;({ readPageNumber } = await server.ssrLoadModule('/src/shared/utils/pagination.ts'))
  const { mockDb } = await server.ssrLoadModule('/src/shared/api/mock/db.ts')
  mockDb.diaries = [{
    id: '7', recordDate: '2026-01-06', title: '留影', content: '校园', mediaIds: ['11', '12'],
  }]
  mockDb.events = [{
    id: '8', eventDate: '2026-01-07', title: '留影', description: '校园', mediaIds: [],
  }]
  mockDb.records = [{ id: '42', title: '预算', content: '本周练习', questions: '如何节省 10%_开支？', studyDate: '2026-01-05' }]
})

after(() => server?.close())

test('学习问题中的符号按原文匹配，摘要来自命中的字段', () => {
  const [record] = listMatchingRecords(['study'], ' %_ ')
  assert.equal(record.id, '42')
  assert.equal(record.snippet, '如何节省 10%_开支？')
  assert.equal(listMatchingRecords(['study'], '预算 本周').length, 0)
  assert.equal(listMatchingRecords(['study'], '')[0].snippet, '本周练习')
})

test('记录封面只来自当前记录的首张关联照片', () => {
  const [event, diary] = listMatchingRecords(['event', 'diary'], '校园')
  assert.equal(event.coverMediaId, null)
  assert.equal(diary.coverMediaId, '11')
})

test('分页保留总页数，非法书签页码回到默认页', () => {
  assert.deepEqual(paginate(['甲', '乙', '丙'], { page: '2', pageSize: '2' }, {}), {
    records: ['丙'], page: 2, pageSize: 2, total: 3, pages: 2,
  })
  assert.equal(paginate([], { page: '1', pageSize: '10' }, {}).pages, 0)
  assert.equal(readPageNumber('2'), 2)
  for (const value of ['1.5', '0', '2147483648', ['2'], null]) assert.equal(readPageNumber(value), 1)
})

test('照片查找按拍摄日筛选，缺日期时采用收录日；指定阶段时不命中', async () => {
  const { mockDb } = await server.ssrLoadModule('/src/shared/api/mock/db.ts')
  mockDb.medias = [
    { id: '20', originalName: '河.jpg', takenDate: '2026-01-02', createdAt: '2026-02-03T12:00:00' },
    { id: '21', originalName: '海.jpg', description: '河畔', takenDate: null, createdAt: '2026-02-03T12:00:00' },
  ]
  const find = scope => listMatchingRecords(['media'], '河', scope).map(row => row.id)
  assert.deepEqual(find({ from: '2026-01-02', to: '2026-01-02' }), ['20'])
  assert.deepEqual(find({ from: '2026-02-03' }), ['21'])
  assert.deepEqual(find({ stageId: '9' }), [])
})

test('相册先排除模板再分页；旧资料保存冲突不会覆盖其他设备的新日期', async () => {
  const load = name => server.ssrLoadModule('/src/shared/api/mock/' + name + '.ts')
  const { registerMediaMock } = await load('modules/media.mock')
  registerMediaMock()
  const { mockLogin } = await load('session')
  mockLogin('photo-editor')
  const { mockDb } = await load('db')
  const api = axios.create({ adapter: (await load('adapter')).mockAdapter })
  const { id } = (await api.post('/media', { originalName: '河.jpg', description: '初稿' })).data.data
  mockDb.medias.unshift({ ...mockDb.medias[0], id: '999', templatePhoto: true, createdAt: '2099-01-01' })
  const page = (await api.get('/media', { params: { ownedOnly: true, pageSize: 1 } })).data.data
  assert.equal(page.total, 1)
  assert.equal(page.records[0].id, id)
  assert.equal((await api.get('/media')).data.data.total, 2)

  const path = '/media/' + id
  const expected = { description: '初稿', takenDate: null }
  const saved = { description: '初稿', takenDate: '2026-03-01' }
  await assert.rejects(api.put(path, { ...saved, expected: { description: '初稿' } }),
    error => error.response?.status === 400 && error.response.data.code === 40001)
  await api.put(path, { ...saved, expected })
  await assert.rejects(api.put(path, { description: '更新', takenDate: null, expected }),
    error => error.response?.status === 409 && error.response.data.code === 40901)
  const latest = (await api.get(path)).data.data
  assert.equal(latest.takenDate, saved.takenDate)
  assert.equal(latest.description, saved.description)
  const merged = (await api.put(path, { ...saved, description: '更新', expected: saved })).data.data
  assert.equal(merged.description, '更新')
  assert.equal(merged.takenDate, saved.takenDate)
})
