import test from 'node:test'
import assert from 'node:assert/strict'
import { reactive } from 'vue'
import { createServer } from 'vite'

test('学习和事件草稿按账号、类型、日期和记录隔离，恢复关联字段', async t => {
  const server = await createServer({ server: { middlewareMode: true, ws: false, watch: null }, appType: 'custom' })
  t.after(() => server.close())
  const { useRecordDraft, recordDraftKey, forgetRecordDraft } = await server.ssrLoadModule('/src/shared/composables/useRecordDraft.ts')
  const rows = new Map()
  globalThis.sessionStorage = {
    getItem: key => rows.get(key), setItem: (key, value) => rows.set(key, value), removeItem: key => rows.delete(key),
  }
  t.after(() => { delete globalThis.sessionStorage })
  for (const type of ['study', 'event']) {
    const key = recordDraftKey('1', type, undefined, '2026-11-30')
    const initial = type === 'study' ? { content: '', questions: '', noteId: '' } : { description: '', mediaIds: [] }
    const form = reactive(structuredClone(initial))
    useRecordDraft(key, form)
    Object.assign(form, type === 'study' ? { content: '学习', questions: '疑问', noteId: '7' } : { description: '事件', mediaIds: ['4', '2'] })
    const reopened = reactive(structuredClone(initial))
    useRecordDraft(key, reopened)
    assert.deepEqual(reopened, form)
    for (const other of [recordDraftKey('2', type, undefined, '2026-11-30'), recordDraftKey('1', type, '2', '2026-11-30')]) {
      const fresh = reactive(structuredClone(initial))
      useRecordDraft(other, fresh)
      assert.deepEqual(fresh, initial)
    }
    forgetRecordDraft(key)
    assert.equal(rows.has(key), false)
  }
})

test('日记草稿区分手选天气、主动清除和旧版缺省，忽略无效编码', async t => {
  const server = await createServer({ server: { middlewareMode: true, ws: false, watch: null }, appType: 'custom' })
  t.after(() => server.close())
  const { readDraft, keepDraft } = await server.ssrLoadModule('/src/modules/diary/draft.ts')
  const rows = new Map()
  globalThis.sessionStorage = {
    getItem: key => rows.get(key), setItem: (key, value) => rows.set(key, value),
  }
  t.after(() => { delete globalThis.sessionStorage })
  const diary = { title: '窗前', content: '写了一页字。', recordDate: '2026-12-12', mediaIds: [] }
  for (const weatherCode of ['LIGHT_RAIN', null]) {
    const entry = { ...diary, weatherCode }
    assert.equal(keepDraft('entry', entry), true)
    assert.deepEqual(readDraft('entry'), entry)
  }
  for (const weatherCode of [undefined, 'INVALID', 'constructor']) {
    rows.set('entry', JSON.stringify({ ...diary, weatherCode }))
    assert.deepEqual(readDraft('entry'), diary)
  }
})
