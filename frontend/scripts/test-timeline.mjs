import assert from 'node:assert/strict'
import { after, before, test } from 'node:test'
import { AxiosHeaders } from 'axios'
import { createServer } from 'vite'
import { effectScope, ref } from 'vue'

let server, snapshotTimeline, matchMock, mockLogin, projectEditedDay, neighboringPeriods, dayNumber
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
  ;({ snapshotTimeline } = await server.ssrLoadModule('/src/shared/api/mock/modules/timelineSnapshot.ts'))
  ;({ projectEditedDay, neighboringPeriods } = await server.ssrLoadModule('/src/modules/timeline/utils/preview.ts'))
  ;({ dayNumber } = await server.ssrLoadModule('/src/modules/timeline/utils/journeyTime.ts'))
  ;({ matchMock } = await server.ssrLoadModule('/src/shared/api/mock/registry.ts'))
  const { registerTimelineMock } = await server.ssrLoadModule('/src/shared/api/mock/modules/timeline.mock.ts')
  ;({ mockLogin } = await server.ssrLoadModule('/src/shared/api/mock/session.ts'))
  mockLogin('timeline-contract-test')
  const { mockDb } = await server.ssrLoadModule('/src/shared/api/mock/db.ts')
  mockDb.diaries = snapshot.diaries
  mockDb.records = snapshot.studyRecords
  mockDb.events = snapshot.events
  mockDb.yearProfiles = snapshot.profiles
  registerTimelineMock()
})

after(async () => { await server?.close() })

test('年鉴错误数跟随视口，重访缓存、移出失败区和重试都同步更新', async () => {
  const { useJourneyData } = await server.ssrLoadModule('/src/modules/timeline/composables/useJourneyData.ts')
  const { journeyRange } = await server.ssrLoadModule('/src/modules/timeline/utils/journeyTime.ts')
  const scope = effectScope()
  let offline = true
  const data = scope.run(() => useJourneyData(ref('all'), ref(journeyRange('2050-01-01', '2017-01-01', '2049-01-01')), {
    years: async from => {
      if (offline && from === 2040) throw new Error('读取失败')
      return []
    },
  }))
  const move = async year => {
    data.loadVisiblePeriods({ center: dayNumber(year + '-07-01'), scale: 1 }, 120)
    await new Promise(resolve => setImmediate(resolve))
  }
  try {
    await move(2020)
    assert.equal(data.errors.value, 0)
    await move(2040)
    assert.equal(data.errors.value, 1)
    await move(2020)
    assert.equal(data.errors.value, 0)
    await move(2040)
    assert.equal(data.errors.value, 1)
    offline = false
    data.retryFailedPeriods()
    await new Promise(resolve => setImmediate(resolve))
    assert.equal(data.errors.value, 0)
    assert.equal(data.getPeriodPreview(dayNumber('2040-07-01'), 'year').status, 'ready')
  } finally {
    scope.stop()
  }
})

test('回顾年月读取历史链接，拒绝非法值和重复参数', async () => {
  const { readReviewPeriod } = await server.ssrLoadModule('/src/modules/timeline/composables/useReviewPeriod.ts')
  const read = query => readReviewPeriod(query, '2026-12-13')
  assert.equal(read({ year: '2001', month: '3' }), '2001-03')
  assert.equal(read({ year: '1000', month: '01' }), '1000-01')
  assert.equal(read({ year: '9999', month: '12' }), '9999-12')
  assert.equal(read({ year: '2007', month: '13' }), '2007-12')
  assert.equal(read({ year: ['2001', '2002'], month: '00' }), '2026-12')
  assert.equal(read({ year: '0999', month: '01' }), '2026-01')
})

test('编辑预览跨月和跨年时使用相邻自然日、月、年', () => {
  assert.deepEqual(
    neighboringPeriods(dayNumber('2024-03-01'), 'day').map(node => node.key),
    ['2024-02-29', '2024-03-01', '2024-03-02'],
  )
  assert.deepEqual(
    neighboringPeriods(dayNumber('2024-01-01'), 'month').map(node => node.key),
    ['2023-12', '2024-01', '2024-02'],
  )
  assert.deepEqual(
    neighboringPeriods(dayNumber('2024-01-01'), 'year').map(node => node.key),
    ['2023', '2024', '2025'],
  )
})

test('改期预览保留原日期的其他记录，并与保存后的日节点一致', () => {
  const timeline = snapshotTimeline(snapshot)
  const edit = {
    level: 'day', type: 'event', id: '5', date: '2024-03-01', originDate: '2024-02-29',
    createdAt: stamp.createdAt, title: '改期后的事件', content: '事件正文', coverMediaId: 'photo', dirty: true,
  }
  const source = projectEditedDay(timeline.day(edit.originDate), edit)
  const target = projectEditedDay(timeline.day(edit.date), edit)
  const committed = snapshotTimeline({
    ...snapshot, events: snapshot.events.map(event => ({ ...event, title: edit.title, eventDate: edit.date })),
  })
  assert.equal(source.eventCount, 0)
  assert.equal(source.preview.id, committed.month(2024, 2).days.at(-1).preview.id)
  assert.equal(target.eventCount, 1)
  assert.equal(target.diaryCount, 1)
  assert.equal(target.preview.title, committed.month(2024, 3).days[0].preview.title)
  assert.equal(target.preview.coverMediaId, 'photo')
  assert.equal(timeline.day(edit.originDate).counts.eventCount, 1)
})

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
  assert.deepEqual(timeline.month(2023, 2), { year: 2023, month: 2, title: null, days: [] })
  assert.deepEqual(timeline.month(2024, 3, 'event'), { year: 2024, month: 3, title: null, days: [] })
})

test('Mock 月份接口与时间线快照采用相同契约', async () => {
  const config = { method: 'get', url: '/timeline/months/2024/2', headers: new AxiosHeaders() }
  const matched = matchMock(config)
  assert.ok(matched)
  const result = await matched.handler(matched.params, undefined, { types: 'study' }, config)
  assert.equal(result.status, 200)
  assert.deepEqual(result.body.data, snapshotTimeline(snapshot).month(2024, 2, 'study'))
})

test('Mock 月度标题独立于代表记录并按账号读取', async () => {
  async function request(method, url, body, query = {}) {
    const config = { method, url, headers: new AxiosHeaders() }
    const matched = matchMock(config)
    assert.ok(matched)
    return (await matched.handler(matched.params, body, query, config)).body.data
  }
  const profileUrl = '/month-profiles/2024/2'
  const monthUrl = '/timeline/months/2024/2'
  await request('put', profileUrl, { title: '开学前的二月', summary: '回顾正文' })
  const year = await request('get', '/timeline/years/2024')
  assert.equal(year.months[1].title, '开学前的二月')
  assert.equal(year.months[1].hasSummary, true)
  assert.equal(year.months[1].preview.title, '重要事件')
  assert.equal((await request('get', monthUrl, undefined, { types: 'diary' })).title, '开学前的二月')
  mockLogin('another-timeline-account')
  assert.equal((await request('get', monthUrl)).title, null)
  assert.equal((await request('get', profileUrl)).summary, null)
  mockLogin('timeline-contract-test')
  await request('put', profileUrl, { title: null, expectedVersion: 1 })
  assert.equal((await request('get', profileUrl)).summary, '回顾正文')
  await request('put', profileUrl, { title: null, summary: null, expectedVersion: 2 })
  assert.equal((await request('get', profileUrl)).summary, null)
  assert.equal((await request('get', monthUrl)).title, null)
})

test('日图与标题分别占位：连续拖动、缩放、窄屏下不撞图，不跨出视口', async () => {
  const { layoutDayPhotos } = await server.ssrLoadModule('/src/modules/timeline/utils/dayPhotos.ts')
  for (const width of [320, 390, 1366]) for (const scale of [32, 42, 60, 80, 100]) {
    for (let center = -.9; center < 1; center += .03) {
      const points = Array.from({ length: 41 }, (_, i) => ({ day: i - 20, x: width / 2 + (i - 20 - center) * scale, y: 190 }))
      const images = layoutDayPhotos(points, width, center)
      assert.ok(images.length >= 2)
      let last = -2
      for (const image of images) {
        assert.ok(image.point.x - image.width / 2 >= last + 5.99)
        last = image.point.x + image.width / 2
        assert.ok(last <= width)
      }
    }
  }
  const anchors = [0, 1, 2].map(day => ({ day, x: 100 + day * 80, y: 190 }))
  const images = layoutDayPhotos(anchors, 360, 1)
  assert.equal(images.length, 3)
  assert.ok(images[1].width > images[0].width)
  assert.ok(images[1].width < layoutDayPhotos([anchors[1]], 360, 1)[0].width)
})

test('预览按原始计数计算改期和编辑，无天气不算冲突，其他记录的天气不能被覆盖', () => {
  const detail = snapshotTimeline(snapshot).day('2024-02-29')
  const edit = { level: 'day', type: 'diary', id: '1', originDate: detail.date, date: detail.date,
    title: '编辑', content: '', originalWeather: 'SUNNY', weatherCode: 'LIGHT_RAIN' }
  const forecast = (weatherCounts, change = {}) => projectEditedDay(detail, { ...edit, ...change }, null, { weatherCounts }).weatherCode
  assert.equal(forecast({ SUNNY: 1 }), 'LIGHT_RAIN')
  assert.equal(forecast({ SUNNY: 2 }), null)
  assert.equal(forecast({ SUNNY: 1, LIGHT_RAIN: 2 }), 'LIGHT_RAIN')
  assert.equal(forecast({ SUNNY: 1, HEAVY_SNOW: 1 }, { weatherCode: null }), 'HEAVY_SNOW')
  assert.equal(forecast({ SUNNY: 1, CLOUDY: 1 }, { date: '2024-03-01' }), 'CLOUDY')
})
