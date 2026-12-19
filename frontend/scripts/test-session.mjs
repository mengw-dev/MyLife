import assert from 'node:assert/strict'
import { after, before, test } from 'node:test'
import axios from 'axios'
import { createPinia } from 'pinia'
import { createServer } from 'vite'

let server, useAuthStore, authApi, ApiError, mockClient
before(async () => {
  server = await createServer({ server: { middlewareMode: true, ws: false, watch: null }, appType: 'custom' })
  ;({ useAuthStore } = await server.ssrLoadModule('/src/stores/auth.ts'))
  ;({ authApi } = await server.ssrLoadModule('/src/modules/auth/api/auth.api.ts'))
  ;({ ApiError } = await server.ssrLoadModule('/src/shared/api/http.ts'))
  const { registerMock } = await server.ssrLoadModule('/src/shared/api/mock/index.ts')
  const { mockAdapter } = await server.ssrLoadModule('/src/shared/api/mock/adapter.ts')
  registerMock()
  mockClient = axios.create({ adapter: mockAdapter })
})

test('封面偏好按账号保存，登录首访只开卷一次，两处开关共享设置', async t => {
  const storage = () => ({
    getItem(key) { return this[key] ?? null },
    setItem(key, value) { this[key] = value },
    removeItem(key) { delete this[key] },
  })
  for (const key of ['sessionStorage', 'localStorage']) {
    const previous = Object.getOwnPropertyDescriptor(globalThis, key)
    Object.defineProperty(globalThis, key, { value: storage(), configurable: true, writable: true })
    t.after(() => {
      if (previous) Object.defineProperty(globalThis, key, previous)
      else delete globalThis[key]
    })
  }
  const { useCoverPreference } = await server.ssrLoadModule('/src/modules/yearbook/coverPreference.ts')
  const auth = useAuthStore(createPinia())
  auth.setSession({ id: '41' })
  const cover = useCoverPreference()
  const settings = useCoverPreference()
  assert.equal(cover.takeFirstOpening(), true)
  assert.equal(cover.takeFirstOpening(), false)
  cover.setEnabled(false)
  assert.equal(settings.enabled.value, false)
  auth.setSession({ id: '42' })
  const other = useCoverPreference()
  assert.equal(other.takeFirstOpening(), true)
  auth.setSession({ id: '41' })
  const returned = useCoverPreference()
  assert.equal(returned.takeFirstOpening(), false)
  settings.setEnabled(true)
  assert.equal(returned.enabled.value, true)
  auth.setSession({ id: '41' })
  assert.equal(returned.takeFirstOpening(), true)
  assert.equal(cover.takeFirstOpening(), false)
})

test('模拟账号各自持有记录，注销账号后凭据失效', async () => {
  const password = '12345678'
  const owner = { username: 'sample_owner', password }
  const account = { username: 'sample_user', password }
  await mockClient.post('/auth/register', owner)
  await mockClient.post('/auth/login', owner)
  await mockClient.post('/diaries', { title: '账号自己的日记', content: '验证隔离', recordDate: '2025-01-02' })
  const ownerPage = await mockClient.get('/diaries')
  assert.ok(ownerPage.data.data.total > 0)
  await assert.rejects(mockClient.get('/diaries', { headers: { 'X-MyLife-User-Id': 'not-the-owner' } }),
    error => error.status === 409 && error.response.data.code === 40909)
  await mockClient.post('/auth/logout')
  await mockClient.post('/auth/register', account)
  await mockClient.post('/auth/login', account)
  const emptyPage = await mockClient.get('/diaries')
  assert.equal(emptyPage.data.data.total, 0)
  await assert.rejects(mockClient.delete('/account'), { status: 400 })
  await assert.rejects(mockClient.delete('/account', { data: { password: 'wrong' } }), { status: 400 })
  assert.equal((await mockClient.get('/auth/me')).data.data.username, account.username)
  await mockClient.delete('/account', { data: { password } })
  await assert.rejects(mockClient.post('/auth/login', account), { status: 401 })
  await mockClient.post('/auth/login', owner)
  const restoredPage = await mockClient.get('/diaries')
  assert.deepEqual(restoredPage.data.data, ownerPage.data.data)
})

test('扉页标题与寄语独立保存，旧客户端更新不清空标题，年份只看有记录的日期', async () => {
  const account = { username: 'yearbook_author', password: 'archive-test-password' }
  await mockClient.post('/auth/register', account)
  await mockClient.post('/auth/login', account)
  const path = '/yearbook/cover'
  const read = async () => (await mockClient.get(path)).data.data
  const initial = await read()
  assert.equal(initial.firstYear, null)
  assert.equal(initial.cover.dedicationTitle, '')
  const content = { title: '我的四年', dedication: '第一行\n第二行', expectedVersion: 0 }
  await assert.rejects(mockClient.put(path, { ...content, dedicationTitle: '长'.repeat(49) }), { status: 400 })
  await mockClient.put(path, { ...content, dedicationTitle: ' 给明天 ' })
  await assert.rejects(mockClient.put(path, content), { status: 409 })
  await mockClient.put(path, { ...content, expectedVersion: 1 })
  await mockClient.post('/diaries', { title: '旧日', content: '晴', recordDate: '2022-09-01' })
  const result = await read()
  assert.equal(result.cover.dedicationTitle, '给明天')
  assert.equal(result.cover.dedication, content.dedication)
  assert.equal(result.firstYear, 2022)
  assert.equal(result.lastYear, 2022)
  await mockClient.post('/auth/logout')
})

test('开发 Mock 年度回顾返回保存结果，删除后列表同步', async () => {
  const account = { username: 'year_profile_reader', password: 'archive-test-password' }
  await mockClient.post('/auth/register', account)
  await mockClient.post('/auth/login', account)
  const saved = (await mockClient.put('/year-profiles/2099', { title: '回顾' })).data.data
  assert.equal(saved.year, 2099)
  assert.equal(saved.title, '回顾')
  assert.deepEqual((await mockClient.get('/year-profiles')).data.data.find(row => row.year === 2099), saved)
  await mockClient.delete('/year-profiles/2099', { params: { expectedVersion: saved.version } })
  assert.equal((await mockClient.get('/year-profiles')).data.data.some(row => row.year === 2099), false)
})

test('被动过期保留同账号草稿和重试凭据，换号、退出或结束体验时清理', async t => {
  const store = useAuthStore(createPinia())
  const owner = { id: '7', username: 'author' }
  const diary = 'mylife.diaryDraft.7.edit.1'
  const note = 'mylife.noteDraft.7.new.abc'
  const retry = 'mylife.recordDraft.7.study.new.2026-10-01:pending-create'
  const other = 'mylife.diaryDraft.70.edit.1'
  const position = 'mylife.searchPosition.7'
  const storage = { removeItem(key) { delete this[key] }, theme: 'light' }
  globalThis.sessionStorage = storage
  t.after(() => { delete globalThis.sessionStorage })
  store.setSession(owner)
  Object.assign(storage, { [diary]: 'D', [note]: 'N', [other]: 'other', [retry]: 'R', [position]: 'P' })
  store.setSession(null, 'expired')
  assert.equal(storage[other], undefined)
  assert.equal(storage[position], undefined)
  store.setSession(owner)
  assert.deepEqual([storage[diary], storage[note], storage[retry]], ['D', 'N', 'R'])
  store.setSession({ id: '70' })
  assert.deepEqual([storage[diary], storage[note], storage[retry]], [undefined, undefined, undefined])
  storage[other] = 'D'
  store.setSession(null)
  assert.equal(storage[other], undefined)
  store.setSession({ ...owner, trial: true })
  storage[diary] = 'D'
  store.setSession(null, 'expired')
  assert.equal(storage[diary], undefined)
  assert.equal(storage.theme, 'light')
})

test('收到无身份的跨标签通知后，先核对账号，再保留同账号草稿或清除已退出账号的数据', async t => {
  const store = useAuthStore(createPinia())
  const owner = { id: '7' }
  const key = 'mylife.diaryDraft.7.edit.8'
  const retry = key + ':pending-create'
  const storage = { removeItem(name) { delete this[name] } }
  globalThis.sessionStorage = storage
  t.after(() => { delete globalThis.sessionStorage })
  store.setSession(owner)
  const me = t.mock.method(authApi, 'me', async () => { throw new ApiError(503, '离线', 503) })
  storage[key] = 'local'
  storage[retry] = 'pending'
  store.setSession(null, 'changed')
  await store.init()
  assert.equal(store.restoreFailed, true)
  assert.equal(storage[key], 'local')
  me.mock.mockImplementation(async () => owner)
  await store.init()
  assert.equal(storage[retry], 'pending')
  store.setSession(null, 'changed')
  me.mock.mockImplementation(async () => ({ id: '8' }))
  await store.init()
  assert.equal(storage[key], undefined)
  assert.equal(storage[retry], undefined)
  const other = 'mylife.noteDraft.8.edit.9'
  storage[other] = 'other'
  store.setSession(null, 'changed')
  me.mock.mockImplementation(async () => { throw new ApiError(40101, '已退出', 401) })
  await store.init()
  assert.equal(storage[other], undefined)
})

test('同路由切换日期、记录类型、照片或年鉴筛选应保护输入，镜头平移不打断编辑', async () => {
  const { changesEditor } = await server.ssrLoadModule('/src/shared/composables/useUnsavedGuard.ts')
  const route = (name, params = {}, query = {}) => ({ name, params, query })
  for (const [name, key] of [['timeline-day', 'date'], ['timeline-entry', 'type']]) {
    assert.equal(changesEditor(route(name, { [key]: 'new' }), route(name, { [key]: 'old' })), true)
  }
  for (const [name, key] of [['manage-albums', 'photo'], ['timeline', 'stageId'], ['timeline-year', 'types']]) {
    assert.equal(changesEditor(route(name, {}, { [key]: 'new' }), route(name)), true)
  }
  assert.equal(changesEditor(route('timeline', {}, { center: '2026-12-10', scale: '25' }), route('timeline')), false)
})

test('切换会话后忽略先前恢复请求，业务请求只带当前账号标识', async t => {
  const { get } = await server.ssrLoadModule('/src/shared/api/http.ts')
  const store = useAuthStore(createPinia())
  let resume
  t.mock.method(authApi, 'me', () => new Promise(resolve => { resume = resolve }))
  const old = store.init()
  store.setSession({ id: '22' })
  resume({ id: '11' })
  await old
  assert.equal(store.user.id, '22')
  const readHeader = () => get('/diaries', undefined, {
    adapter: async config => ({ config, data: { code: 0, data: config.headers.get('X-MyLife-User-Id') } }),
  })
  assert.equal(await readHeader(), '22')
  store.setSession(null, 'changed')
  assert.equal(store.initialized, false)
  assert.equal(await readHeader(), undefined)
})

test('设备会话接口只发送设备键，列表与退出均由页面反馈结果', async t => {
  const { default: http } = await server.ssrLoadModule('/src/shared/api/http.ts')
  const previous = http.defaults.adapter
  const documentDescriptor = Object.getOwnPropertyDescriptor(globalThis, 'document')
  t.after(() => {
    http.defaults.adapter = previous
    if (documentDescriptor) Object.defineProperty(globalThis, 'document', documentDescriptor)
    else delete globalThis.document
  })
  globalThis.document = { cookie: 'XSRF-TOKEN=local-fixture' }
  const requests = []
  const sessions = [{ key: 'test-key', current: false, lastActiveAt: '2026-01-01T00:00:00Z' }]
  http.defaults.adapter = async config => {
    requests.push([config.method, config.url, config.quiet])
    return { config, data: { code: 0, data: config.method === 'get' ? sessions : null } }
  }
  assert.deepEqual(await authApi.listDeviceSessions(), sessions)
  assert.equal(await authApi.revokeDeviceSession(sessions[0].key), null)
  assert.deepEqual(requests, [['get', '/auth/sessions', true], ['delete', '/auth/sessions/test-key', true]])
})

test('日记与笔记草稿保留各自入口，编辑键不丢长整型 ID', async () => {
  const { cloudDraftLocation } = await server.ssrLoadModule('/src/shared/utils/cloudDraftLocation.ts')
  const id = '9007199254740993'
  const draft = '00000000-1111-2222-3333-444444444444'
  for (const routes of [
    { edit: 'library-edit', create: 'library-new' },
    { edit: 'manage-note-edit', create: 'manage-note-new' },
  ]) {
    assert.deepEqual(cloudDraftLocation('edit.' + id, routes), { name: routes.edit, params: { id } })
    assert.deepEqual(cloudDraftLocation('new.' + draft, routes), { name: routes.create, query: { draft } })
  }
})

after(() => server?.close())

test('会话查询暂时失败后可以重试，两个同时打开的入口共享恢复请求', async (t) => {
  const store = useAuthStore(createPinia())
  const account = { id: '42', username: 'reader' }
  const me = t.mock.method(authApi, 'me', async () => { throw new ApiError(503, '服务暂不可用', 503) })
  await Promise.all([store.init(), store.init()])
  assert.equal(me.mock.callCount(), 1)
  assert.equal(store.restoreFailed, true)
  assert.equal(store.initialized, false)
  me.mock.mockImplementation(async () => account)
  await store.init()
  assert.equal(store.user.id, account.id)
  assert.equal(store.initialized, true)
  assert.equal(store.restoreFailed, false)
})

test('明确未登录时结束恢复，后续导航复用匿名状态', async (t) => {
  const store = useAuthStore(createPinia())
  const me = t.mock.method(authApi, 'me', async () => { throw new ApiError(40101, '未登录', 401) })
  await store.init()
  await store.init()
  assert.equal(me.mock.callCount(), 1)
  assert.equal(store.isLoggedIn, false)
  assert.equal(store.initialized, true)
  assert.equal(store.restoreFailed, false)
})
