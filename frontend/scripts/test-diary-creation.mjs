import assert from 'node:assert/strict'
import test from 'node:test'
import { AxiosError } from 'axios'
import { createServer } from 'vite'

test('日记提交响应丢失，重新打开草稿后使用原标识和原内容重试', async t => {
  const server = await createServer({
    server: { middlewareMode: true, ws: false, watch: null },
    optimizeDeps: { noDiscovery: true, include: [] },
    appType: 'custom',
  })
  t.after(() => server.close())
  const { registerDiaryMock } = await server.ssrLoadModule('/src/shared/api/mock/modules/diary.mock.ts')
  const { mockLogin } = await server.ssrLoadModule('/src/shared/api/mock/session.ts')
  const { mockAdapter } = await server.ssrLoadModule('/src/shared/api/mock/adapter.ts')
  const { default: http } = await server.ssrLoadModule('/src/shared/api/http.ts')
  const { useDiaryCreation } = await server.ssrLoadModule('/src/modules/diary/useDiaryCreation.ts')
  const { diaryApi } = await server.ssrLoadModule('/src/modules/diary/api/diary.api.ts')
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
  registerDiaryMock()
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
  const request = { title: '在路上', content: '原正文', recordDate: '2026-11-01', stageId: null, mediaIds: [] }
  await assert.rejects(useDiaryCreation(draft).create(request))
  const reopened = useDiaryCreation(draft)
  assert.equal(accepted.length, 1)
  assert.deepEqual(reopened.pending.value.request, request)
  assert.equal(useDiaryCreation('diary-author.new.second').pending.value, null)
  const replay = await reopened.create({ ...request, content: '不能替换上次请求' })
  assert.deepEqual(accepted[0], accepted[1])
  assert.equal(replay.id, accepted[0].id)
  assert.equal(useDiaryCreation(draft).pending.value, null)
  await assert.rejects(diaryApi.create({ ...request, content: '另一篇' }, accepted[0].key), error => error.code === 40904)
  await diaryApi.remove(replay.id)
  await assert.rejects(diaryApi.create(request, accepted[0].key), error => error.code === 40904)
  const next = await reopened.create(request)
  assert.notEqual(next.id, replay.id)
  assert.notEqual(accepted.at(-1).key, accepted[0].key)
})
