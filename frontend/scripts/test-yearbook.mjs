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

test('后来使用独立数字 ID，重复提交不重复追加，删除后不能被旧请求还原', async () => {
  mockLogin('yearbook-append')
  const diary = { recordDate: '2023-03-01', title: '第一天', content: '新学期' }
  const { id } = (await api.post('/diaries', diary)).data.data
  const path = '/yearbook/diaries/' + id + '/afterthoughts'
  const request = path + '/' + crypto.randomUUID()
  const append = () => api.put(request, { content: '一年后' })
  const [note] = (await append()).data.data
  assert.match(note.id, /^[1-9]\d*$/)
  assert.deepEqual((await append()).data.data, [note])
  await api.delete(path + '/' + note.id)
  await assert.rejects(append(), cause => cause.response?.data.code === 40901)
  assert.deepEqual((await api.get(path)).data.data, [])
})

test('折页和照片关联按日期倒序，同日同类型按数字 ID 升序', async () => {
  mockLogin('yearbook-order')
  const media = (await api.post('/media', { originalName: '相片.jpg' })).data.data
  const ids = []
  for (const recordDate of ['2022-04-01', '2022-04-01', '2023-05-02']) {
    const { id } = (await api.post('/diaries', {
      recordDate, title: '返校', content: '回到校园', mediaIds: [media.id],
    })).data.data
    ids.push(id)
    await api.put('/yearbook/bookmarks/diary/' + id + '?folded=true')
  }
  const bookmarks = (await api.get('/yearbook/bookmarks')).data.data
  assert.deepEqual(bookmarks.map(row => row.id), [ids[2], ids[0], ids[1]])
  assert.deepEqual((await api.get('/yearbook/photos/' + media.id + '/entries')).data.data, bookmarks)
})
