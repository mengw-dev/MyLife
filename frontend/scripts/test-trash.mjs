import assert from 'node:assert/strict'
import test from 'node:test'
import axios from 'axios'
import { createServer } from 'vite'

test('最近删除按账号隔离，先恢复事件再恢复日记也能找回关联', async t => {
  const server = await createServer({
    server: { middlewareMode: true, ws: false, watch: null },
    optimizeDeps: { noDiscovery: true, include: [] },
    appType: 'custom',
  })
  t.after(() => server.close())
  const load = file => server.ssrLoadModule('/src/shared/api/mock/' + file + '.ts')
  const { registerDiaryMock } = await load('modules/diary.mock')
  const { registerEventMock } = await load('modules/event.mock')
  const { registerTrashMock } = await load('modules/trash.mock')
  const { mockLogin } = await load('session')
  const { mockAdapter } = await load('adapter')
  registerDiaryMock()
  registerEventMock()
  registerTrashMock()
  const api = axios.create({ adapter: mockAdapter })
  mockLogin('first')
  const diary = (await api.post('/diaries', { title: '周记', content: '正文', recordDate: '2026-11-01' })).data.data.id
  const event = (await api.post('/events', { title: '实习', eventDate: '2026-11-01', diaryId: diary })).data.data.id
  await api.delete('/diaries/' + diary)
  await api.delete('/events/' + event)
  const { records, total } = (await api.get('/deleted-records')).data.data
  assert.equal(total, 2)
  const restorePath = row => '/deleted-records/' + row.id + '/restore'
  mockLogin('second')
  assert.equal((await api.get('/deleted-records')).data.data.total, 0)
  await assert.rejects(api.post(restorePath(records[0])), e => e.response.status === 404)
  mockLogin('first')
  for (const row of records) await api.post(restorePath(row))
  assert.equal((await api.get('/events/' + event)).data.data.diaryId, diary)
  assert.equal((await api.get('/deleted-records')).data.data.total, 0)
})
