import assert from 'node:assert/strict'
import { after, before, test } from 'node:test'
import { AxiosHeaders } from 'axios'
import { createServer } from 'vite'

let server, snapshotTimeline, demoTimeline, matchMock
const stamp = { createdAt: '2024-02-01T08:00:00', updatedAt: '2024-02-01T08:00:00', stageId: null }
const snapshot = {
  diaries: ['2024-02-29', '2024-02-01', '2024-03-01'].map((recordDate, index) => ({
    ...stamp, id: String(index + 1), recordDate, title: recordDate, content: '日记正文', mediaIds: [],
  })),
  studyRecords: [{ ...stamp, id: '4', studyDate: '2024-02-29', title: '学习', content: '学习正文' }],
  events: [{ ...stamp, id: '5', eventDate: '2024-02-29', title: '重要事件', description: '事件正文', mediaIds: ['photo'] }],
  profiles: [],
}

before(async () => {
  server = await createServer({
    server: { middlewareMode: true, ws: false, watch: null },
    appType: 'custom',
    optimizeDeps: { noDiscovery: true, include: [] },
  })
  ;({ snapshotTimeline } = await server.ssrLoadModule('/src/modules/timeline/demo/snapshotTimeline.ts'))
  ;({ demoTimeline } = await server.ssrLoadModule('/src/modules/timeline/demo/demoTimeline.ts'))
  ;({ matchMock } = await server.ssrLoadModule('/src/shared/api/mock/registry.ts'))
  const { registerTimelineMock } = await server.ssrLoadModule('/src/shared/api/mock/modules/timeline.mock.ts')
  const { mockLogin } = await server.ssrLoadModule('/src/shared/api/mock/session.ts')
  mockLogin('timeline-contract-test')
  const { mockDb } = await server.ssrLoadModule('/src/shared/api/mock/db.ts')
  mockDb.diaries = snapshot.diaries
  mockDb.records = snapshot.studyRecords
  mockDb.events = snapshot.events
  mockDb.yearProfiles = snapshot.profiles
  registerTimelineMock()
})

after(async () => { await server?.close() })

test('月份详情保留年月，日期稀疏有序且保留代表记录', () => {
  const detail = snapshotTimeline(snapshot).month(2024, 2)
  assert.equal(detail.year, 2024)
  assert.equal(detail.month, 2)
  assert.deepEqual(detail.days.map(day => day.date), ['2024-02-01', '2024-02-29'])
  assert.equal(detail.days[1].diaryCount, 1)
  assert.equal(detail.days[1].studyCount, 1)
  assert.equal(detail.days[1].eventCount, 1)
  assert.equal(detail.days[1].preview.id, '5')
  assert.equal(detail.days[1].preview.coverMediaId, 'photo')
})

test('月份筛选与空月保持详情对象结构', () => {
  const timeline = snapshotTimeline(snapshot)
  const filtered = timeline.month(2024, 2, 'study')
  assert.deepEqual(filtered.days.map(day => day.date), ['2024-02-29'])
  assert.equal(filtered.days[0].diaryCount, 0)
  assert.equal(filtered.days[0].eventCount, 0)
  assert.equal(filtered.days[0].preview.type, 'study')
  assert.deepEqual(timeline.month(2023, 2), { year: 2023, month: 2, days: [] })
  assert.deepEqual(timeline.month(2024, 3, 'event'), { year: 2024, month: 3, days: [] })
})

test('演示时间线返回月份详情对象', () => {
  const detail = demoTimeline.month(2025, 6)
  assert.equal(detail.year, 2025)
  assert.equal(detail.month, 6)
  assert.ok(detail.days.some(day => day.date === '2025-06-12'))
})

test('Mock 月份接口与时间线快照采用相同契约', async () => {
  const config = { method: 'get', url: '/timeline/months/2024/2', headers: new AxiosHeaders() }
  const matched = matchMock(config)
  assert.ok(matched)
  const result = await matched.handler(matched.params, undefined, { types: 'study' }, config)
  assert.equal(result.status, 200)
  assert.deepEqual(result.body.data, snapshotTimeline(snapshot).month(2024, 2, 'study'))
})
