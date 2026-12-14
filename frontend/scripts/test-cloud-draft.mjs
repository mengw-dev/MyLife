import assert from 'node:assert/strict'
import { after, before, test } from 'node:test'
import { createPinia } from 'pinia'
import { createServer } from 'vite'
import { effectScope } from 'vue'

let server, useAuthStore, useCloudDraft
before(async () => {
  server = await createServer({
    configFile: 'vite.config.ts',
    server: { middlewareMode: true, ws: false, watch: null },
    optimizeDeps: { noDiscovery: true, include: [] },
    appType: 'custom',
  })
  ;({ useAuthStore } = await server.ssrLoadModule('/src/stores/auth.ts'))
  ;({ useCloudDraft } = await server.ssrLoadModule('/src/shared/composables/useCloudDraft.ts'))
})
after(() => server?.close())

function openDraft(t, gateway) {
  const auth = useAuthStore(createPinia())
  auth.setSession({ id: '8' })
  const scope = effectScope()
  const previous = Object.getOwnPropertyDescriptor(globalThis, 'window')
  Object.defineProperty(globalThis, 'window', { value: new EventTarget(), configurable: true })
  t.after(() => {
    scope.stop()
    if (previous) Object.defineProperty(globalThis, 'window', previous)
    else delete globalThis.window
  })
  return scope.run(() => useCloudDraft({
    key: 'edit.23',
    localKey: 'fixture',
    available: true,
    gateway,
    valid: () => true,
    equals: (a, b) => a?.text === b?.text,
    forCopy: fields => fields,
    isConflict: () => false,
  }))
}

test('恢复网络时边读边写不能用新修订号覆盖未读过的云稿', async t => {
  let reads = 0, writes = 0, resolve
  const draft = openDraft(t, {
    async get() {
      if (++reads === 1) throw new Error('offline')
      return new Promise(done => { resolve = done })
    },
    async save() { writes++ },
  })
  await draft.initialize()
  assert.equal(draft.status.value, 'local')
  const retries = [draft.retry(), draft.retry()]
  draft.setFields({ text: '本机新输入' })
  resolve({ revision: 5, fields: { text: '另一台设备' } })
  await Promise.all(retries)
  assert.equal(reads, 2)
  assert.equal(draft.status.value, 'conflict')
  assert.equal(draft.remote.value.text, '另一台设备')
  assert.equal(draft.publishRevision.value, undefined)
  assert.equal(writes, 0)
})

test('恢复到原文立即离开，等待删除旧云稿，不依赖防抖计时器', async t => {
  const deletes = []
  const draft = openDraft(t, {
    get: async () => ({ revision: 3, fields: { text: '上次同步' } }),
    async discard(key, revision) {
      deletes.push([key, revision])
      return { revision: 4, fields: null }
    },
  })
  draft.setFields(await draft.initialize())
  assert.equal(draft.safelySynced.value, true)
  draft.setFields(null)
  assert.equal(draft.pendingClear.value, true)
  await draft.settleClear()
  assert.deepEqual(deletes, [['edit.23', 3]])
  assert.equal(draft.publishRevision.value, 4)
  assert.equal(draft.pendingClear.value, false)
  assert.equal(draft.status.value, 'idle')
})

test('撤销后若又继续输入，不应删除当前云稿；慢删除失败允许保留并再次同步', async t => {
  let count = 0
  const draft = openDraft(t, {
    get: async () => ({ revision: 7, fields: { text: '版本七' } }),
    async discard() { count++; throw new Error('offline') },
  })
  draft.setFields(await draft.initialize())
  draft.setFields(null)
  const settle = draft.settleClear()
  draft.setFields({ text: '新内容' })
  await settle
  assert.equal(count, 0)
  await assert.rejects(draft.discard(), /offline/)
  assert.equal(count, 1)
  assert.equal(draft.status.value, 'waiting')
  assert.equal(draft.remote.value.text, '版本七')
})

test('旧的冲突查询后到，不应覆盖已选中的云端快照', async t => {
  let reads = 0, resolve
  const draft = openDraft(t, {
    get: async () => ++reads === 1
      ? new Promise(done => { resolve = done })
      : { revision: 9, fields: { text: '版本九' } },
  })
  const first = draft.publishConflict()
  await draft.chooseRemote()
  resolve({ revision: 8, fields: { text: '版本八' } })
  await first
  assert.equal(draft.safelySynced.value, true)
  assert.equal(draft.publishRevision.value, 9)
  assert.equal(draft.remote.value.text, '版本九')
})
