import assert from 'node:assert/strict'
import test from 'node:test'
import { AxiosError } from 'axios'
import { createServer } from 'vite'

const scenarios = [
  { module: 'diary', form: 'Diary', api: 'diaryApi', title: '日记', date: 'recordDate', conflict: 40904 },
  { module: 'study', form: 'StudyRecord', api: 'studyApi', title: '学习记录', date: 'studyDate', conflict: 40906 },
  { module: 'event', form: 'Event', api: 'eventApi', title: '事件', date: 'eventDate', conflict: 40906 },
]

for (const scenario of scenarios) test(scenario.title + '创建响应丢失后重试返回原记录', async t => {
  const server = await createServer({
    server: { middlewareMode: true, ws: false, watch: null },
    optimizeDeps: { noDiscovery: true, include: [] },
    appType: 'custom',
  })
  t.after(() => server.close())
  const mocks = await server.ssrLoadModule('/src/shared/api/mock/modules/' + scenario.module + '.mock.ts')
  const { mockLogin } = await server.ssrLoadModule('/src/shared/api/mock/session.ts')
  const { mockAdapter } = await server.ssrLoadModule('/src/shared/api/mock/adapter.ts')
  const { default: http } = await server.ssrLoadModule('/src/shared/api/http.ts')
  const name = 'use' + scenario.form + 'Creation'
  const { [name]: useCreation } = await server.ssrLoadModule('/src/modules/' + scenario.module + '/' + name + '.ts')
  const { [scenario.api]: api } = await server.ssrLoadModule('/src/modules/' + scenario.module + '/api/' + scenario.module + '.api.ts')
  const storage = new Map()
  const globals = {
    sessionStorage: {
      getItem: key => storage.get(key),
      setItem: (key, value) => storage.set(key, value),
      removeItem: key => storage.delete(key),
    },
    document: { cookie: 'XSRF-TOKEN=test' },
  }
  for (const [key, value] of Object.entries(globals)) {
    const original = Object.getOwnPropertyDescriptor(globalThis, key)
    Object.defineProperty(globalThis, key, { value, configurable: true })
    t.after(() => original ? Object.defineProperty(globalThis, key, original) : Reflect.deleteProperty(globalThis, key))
  }
  const register = { diary: 'registerDiaryMock', study: 'registerStudyMock', event: 'registerEventMock' }
  mocks[register[scenario.module]]()
  mockLogin('diary-author')
  const accepted = []
  http.defaults.adapter = async config => {
    const response = await mockAdapter(config)
    if (config.method === 'post') {
      accepted.push({ id: response.data.data.id, key: config.headers.get('Idempotency-Key') })
      if (accepted.length === 1) throw new AxiosError('连接中断', 'ERR_NETWORK', config)
    }
    return response
  }
  const draft = 'diary-author.new.first'
  const request = { title: '在路上', content: '原正文', [scenario.date]: '2026-11-01', stageId: null, mediaIds: [] }
  await assert.rejects(useCreation(draft).create(request))
  const reopened = useCreation(draft)
  assert.equal(accepted.length, 1)
  assert.deepEqual(reopened.pending.value.request, request)
  assert.equal(useCreation('diary-author.new.second').pending.value, null)
  const replay = await reopened.create({ ...request, title: '不能替换上次请求' })
  assert.deepEqual(accepted[0], accepted[1])
  assert.equal(replay.id, accepted[0].id)
  assert.equal(useCreation(draft).pending.value, null)
  await assert.rejects(api.create({ ...request, title: '另一篇' }, accepted[0].key), error => error.code === scenario.conflict)
  await assert.rejects(api.remove(replay.id, 1), error => error.status === 409)
  assert.equal((await api.get(replay.id)).id, replay.id)
  await api.remove(replay.id, 0)
  await assert.rejects(api.create(request, accepted[0].key), error => error.code === scenario.conflict)
  const next = await reopened.create(request)
  assert.notEqual(next.id, replay.id)
  assert.notEqual(accepted.at(-1).key, accepted[0].key)

  const { ApiError } = await server.ssrLoadModule('/src/shared/api/http.ts')
  http.defaults.adapter = async () => { throw new ApiError(-1, 'offline') }
  await assert.rejects(reopened.create(request))
  const savedKey = reopened.pending.value.requestKey
  for (const [code, status] of [[40101, 401], [42901, 429], [50000, 503]]) {
    http.defaults.adapter = async () => { throw new ApiError(code, 'retry', status) }
    await assert.rejects(reopened.create(request))
    assert.equal(reopened.pending.value.requestKey, savedKey)
  }
  http.defaults.adapter = async () => { throw new ApiError(40401, '关联记录不存在', 404) }
  await assert.rejects(reopened.create(request))
  assert.equal(useCreation(draft).pending.value, null)

  if (scenario.module === 'diary') {
    for (const data of ['<html>maintenance</html>', { message: 'busy' }, { code: 0 }, { code: 0, data: {} },
      { code: 0, data: { id: 91 } }, { code: 0, data: { id: '' } }]) {
      http.defaults.adapter = async config => ({ config, data, status: 200, headers: {} })
      const invalid = useCreation(draft)
      await assert.rejects(invalid.create(request), error => error.writeUncertain)
      assert.deepEqual(useCreation(draft).pending.value.request, request)
      invalid.discard()
    }
  }
})
