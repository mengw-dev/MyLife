import assert from 'node:assert/strict'
import { after, before, test } from 'node:test'
import { createServer } from 'vite'

let server
let listMatchingRecords
let paginate
let readPageNumber

before(async () => {
  server = await createServer({
    server: { middlewareMode: true, hmr: false, watch: null },
    appType: 'custom',
    optimizeDeps: { noDiscovery: true, include: [] },
  })
  ;({ listMatchingRecords } = await server.ssrLoadModule('/src/shared/api/mock/recordSearch.ts'))
  ;({ paginate } = await server.ssrLoadModule('/src/shared/api/mock/registry.ts'))
  ;({ readPageNumber } = await server.ssrLoadModule('/src/shared/utils/pagination.ts'))
  const { mockDb } = await server.ssrLoadModule('/src/shared/api/mock/db.ts')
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

test('分页保留总页数，非法书签页码回到默认页', () => {
  assert.deepEqual(paginate(['甲', '乙', '丙'], 2, 2), {
    records: ['丙'], page: 2, pageSize: 2, total: 3, pages: 2,
  })
  assert.equal(paginate([], 1, 10).pages, 0)
  assert.equal(readPageNumber('2'), 2)
  for (const value of ['1.5', '0', '2147483648', ['2'], null]) assert.equal(readPageNumber(value), 1)
})
