import assert from 'node:assert/strict'
import { after, before, test } from 'node:test'
import axios from 'axios'
import { createServer } from 'vite'

let server, api, mockLogin
before(async () => {
  server = await createServer({
    configFile: 'vite.config.ts',
    server: { middlewareMode: true, ws: false, watch: null },
    optimizeDeps: { noDiscovery: true, include: [] },
    appType: 'custom',
  })
  const load = name => server.ssrLoadModule('/src/shared/api/mock/' + name + '.ts')
  const { registerMock } = await load('index')
  registerMock()
  mockLogin = (await load('session')).mockLogin
  api = axios.create({ adapter: (await load('adapter')).mockAdapter })
})
after(() => server?.close())

const invalid = error => error.response?.status === 400 && error.response.data.code === 40001
const missing = error => error.response?.status === 404 && error.response.data.code === 40401

test('年鉴按账号聚合日期，折角、照片关联和补写保留同一篇原文', async () => {
  mockLogin('book-owner')
  const get = async path => (await api.get('/yearbook/' + path)).data.data
  assert.equal((await get('cover')).firstYear, null)
  const mediaId = (await api.post('/media', { originalName: '夏日.jpg' })).data.data.id
  const diary = { title: '夏天', content: '那天在湖边', recordDate: '2020-06-01', mediaIds: [mediaId] }
  const id = (await api.post('/diaries', diary)).data.data.id
  await api.post('/diaries', { ...diary, recordDate: '2022-01-03', mediaIds: [] })
  const cover = await get('cover')
  assert.deepEqual([cover.firstYear, cover.lastYear], [2020, 2022])
  assert.deepEqual(await get('memories?random=true&previous=2020-06-01'), ['2022-01-03'])
  await api.put('/yearbook/bookmarks/diary/' + id + '?folded=true')
  assert.deepEqual(await get('bookmarks'), await get('photos/' + mediaId + '/entries'))
  const path = 'diaries/' + id + '/afterthoughts'
  const key = crypto.randomUUID()
  for (let i = 0; i < 2; i++) {
    await api.put('/yearbook/' + path + '/' + key, { content: '又过了一年' })
  }
  assert.equal((await get(path)).length, 1)
  assert.equal((await api.get('/diaries/' + id)).data.data.content, diary.content)
  mockLogin('book-guest')
  assert.deepEqual(await get('bookmarks'), [])
  await assert.rejects(get(path), missing)
  await assert.rejects(get('photos/' + mediaId + '/entries'), missing)
})

test('Mock 笔记创建检查正文、分类和当前账号照片，失败不产生记录', async () => {
  mockLogin('other')
  const foreign = (await api.post('/media', { originalName: 'other.jpg' })).data.data.id
  mockLogin('writer')
  const categoryId = (await api.post('/knowledge/categories', { name: '课堂' })).data.data.id
  const photo = (await api.post('/media', { originalName: 'mine.jpg' })).data.data.id
  const note = { title: '课程', categoryId, contentMarkdown: '第一课' }
  const create = changes => api.post('/knowledge/notes', { ...note, ...changes })
  for (const changes of [{ title: '字'.repeat(201) }, { categoryId: null }, { contentMarkdown: ' ' },
    { mediaIds: [null] }, { mediaIds: Array(51).fill(photo) }]) {
    await assert.rejects(create(changes), invalid)
  }
  await assert.rejects(create({ categoryId: '99999' }), missing)
  await assert.rejects(create({ mediaIds: [photo, foreign] }), missing)
  assert.equal((await api.get('/knowledge/notes')).data.data.total, 0)
  const { id } = (await create({ mediaIds: [photo, photo] })).data.data
  const path = '/knowledge/notes/' + id
  const original = (await api.get(path)).data.data
  assert.deepEqual(original.mediaIds, [photo])
  await assert.rejects(api.put(path, { ...note, expectedVersion: 0, mediaIds: [foreign] }), missing)
  assert.deepEqual((await api.get(path)).data.data, original)
})

test('Mock 阶段排序整批验证，失败保留顺序，成功一次应用', async () => {
  mockLogin('organizer')
  const create = async name => (await api.post('/life-stages', { name, startDate: '2026-01-01' })).data.data.id
  const a = await create('春')
  const b = await create('夏')
  const get = async () => (await api.get('/life-stages')).data.data
  const initial = await get()
  const put = items => api.put('/life-stages/order', { items })
  const first = { id: a, sortOrder: 9 }
  for (const items of [[], [null], [first, first], [first, { id: b, sortOrder: 1.5 }]]) {
    await assert.rejects(put(items), invalid)
  }
  await assert.rejects(put([first, { id: '99999', sortOrder: 1 }]), missing)
  assert.deepEqual(await get(), initial)
  await put([first, { id: b, sortOrder: 1 }])
  assert.deepEqual((await get()).map(row => [row.id, row.sortOrder]), [[b, 1], [a, 9]])
})

test('Mock 列表拒绝非法分页并保留各自的默认值', async () => {
  mockLogin('reader')
  for (const path of ['/diaries', '/events', '/study-records', '/knowledge/notes', '/media',
    '/timeline/records', '/deleted-records', '/search?q=课']) {
    for (const params of [{ page: 'abc' }, { page: '1.5' }, { page: '1e2' }, { page: 0 },
      { pageSize: 0 }, { pageSize: 101 }]) {
      await assert.rejects(api.get(path, { params }), invalid)
    }
    const page = (await api.get(path)).data.data
    assert.equal(page.page, 1)
    assert.equal(page.pageSize, path.startsWith('/search') ? 10 : 20)
    assert.equal((await api.get(path, { params: { pageSize: 100 } })).data.data.pageSize, 100)
  }
  await assert.rejects(api.get('/timeline/years/2026?eventPageSize=101'), invalid)
  await assert.rejects(api.get('/timeline/days/2026-12-13?studyPage=0'), invalid)
})

test('阶段原值冲突时保留较新的排序，笔记选择器仅返回最小字段', async () => {
  mockLogin('record-boundaries')
  const stage = { name: '第一学年', startDate: '2023-09-01', sortOrder: 3 }
  const path = '/life-stages/' + (await api.post('/life-stages', stage)).data.data.id
  await api.put(path, { ...stage, expected: stage, sortOrder: 5 })
  await assert.rejects(api.put(path, { ...stage, expected: stage, name: '旧版' }), { status: 409 })
  assert.equal((await api.get(path)).data.data.sortOrder, 5)
  const categoryId = (await api.post('/knowledge/categories', { name: '新分类' })).data.data.id
  const id = (await api.post('/knowledge/notes', { title: '课堂笔记', categoryId, contentMarkdown: '期末' })).data.data.id
  const result = (await api.get('/knowledge/notes/options', { params: { id, keyword: '期末' } })).data.data
  assert.equal(result.total, 1)
  assert.deepEqual(Object.keys(result.records[0]).sort(), ['createdAt', 'id', 'title'])
})

test('阶段冲突保留本次输入，带回未改动的最新字段，标明双方都改过的内容', async () => {
  const { mergeStageFields } = await server.ssrLoadModule('/src/modules/life-stage/mergeStageFields.ts')
  const base = { name: '大学', description: '开学', sortOrder: 3, coverMediaId: '10', startDate: '2022-09-01', endDate: null }
  const local = { ...base, name: '大学四年', description: null }
  const latest = { ...base, name: '校园', sortOrder: 1, coverMediaId: '11' }
  const { fields, conflicts } = mergeStageFields(base, local, latest)
  assert.deepEqual(fields, { ...local, sortOrder: 1, coverMediaId: '11' })
  assert.deepEqual(conflicts, ['名称：校园'])
  assert.equal(latest.description, '开学')
})

test('阶段关联照片必须显式传数组，拒绝无效引用时保留原图', async () => {
  mockLogin('stage-photos')
  const { id } = (await api.post('/life-stages', { name: '假期', startDate: '2026-07-01' })).data.data
  const photo = (await api.post('/media', { originalName: '雨.jpg' })).data.data.id
  const path = '/life-stages/' + id
  const set = body => api.put(path + '/media', body)
  await set({ mediaIds: [photo, photo] })
  for (const body of [{}, { mediaIds: null }, { mediaIds: Array(51).fill(photo) }]) {
    await assert.rejects(set(body), invalid)
  }
  await assert.rejects(set({ mediaIds: ['missing'] }), missing)
  assert.deepEqual((await api.get(path)).data.data.mediaIds, [photo])
  await set({ mediaIds: [] })
  assert.deepEqual((await api.get(path)).data.data.mediaIds, [])
})

test('目录按日期跨页定位，月历去重，过滤后前后邻近日期按时间而非翻页方向排列', async () => {
  mockLogin('day-locator')
  const create = recordDate => api.post('/diaries', { title: '旧校门', content: '从前', recordDate, mediaIds: [] })
  for (let i = 0; i < 21; i++) await create('2026-02-03')
  await create('2024-12-31')
  await create('2023-09-01')
  const read = async (action, date, q = '校门') =>
    (await api.get('/timeline/records/' + action, { params: { date, q } })).data.data
  assert.deepEqual(await read('calendar', '2026-02-01'), [{ type: 'diary', date: '2026-02-03' }])
  const result = await read('position', '2024-12-31')
  assert.equal(result.offset, 21)
  assert.equal(result.count, 1)
  assert.equal(result.previousDate, '2023-09-01')
  assert.equal(result.nextDate, '2026-02-03')
  assert.equal((await read('position', '2024-12-31', '别处')).count, 0)
  await assert.rejects(read('calendar', '2024-02-31'), invalid)
})
