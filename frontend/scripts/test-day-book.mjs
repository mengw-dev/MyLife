import assert from 'node:assert/strict'
import { after, before, test } from 'node:test'
import { createServer } from 'vite'

let server, book, listOrigin
before(async () => {
  server = await createServer({
    configFile: 'vite.config.ts',
    server: { middlewareMode: true, ws: false, watch: null },
    optimizeDeps: { noDiscovery: true, include: [] },
    appType: 'custom',
  })
  book = await server.ssrLoadModule('/src/modules/timeline/utils/dayBook.ts')
  ;({ listOrigin } = await server.ssrLoadModule('/src/shared/utils/listOrigin.ts'))
})
after(() => server?.close())

test('翻页只走匹配日，空白日期能向两边定位，指定页码使用全书', () => {
  const dates = ['2024-02-20', '2024-02-22', '2024-02-24']
  assert.deepEqual(book.neighbors(dates, dates[0]), { prev: undefined, next: dates[1] })
  assert.deepEqual(book.neighbors(dates, '2024-02-21'), { prev: dates[0], next: dates[1] })
  assert.deepEqual(book.neighbors(dates, dates[2]), { prev: dates[1], next: undefined })
  const matching = [dates[0], dates[2]]
  assert.equal(book.neighbors(matching, dates[0]).next, dates[2])
  assert.equal(book.pageJump('2', dates), dates[1])
  for (const invalid of ['1.5', '-1', '0', '4', '1e0']) assert.equal(book.pageJump(invalid, dates), undefined)
  dates.splice(1, 0, '2024-02-21')
  assert.equal(book.pageJump('3', dates), '2024-02-22')
})

test('只允许固定来源，目录到正文到单篇往返不丢定位', () => {
  const path = '/timeline/day/2024-02-29'
  const back = '/manage/library?view=catalog&q=毕业&page=2'
  const from = path + '?' + new URLSearchParams({ source: 'catalog', focusId: '101', focusType: 'event', back, edit: '1' })
  const result = listOrigin(from, path)
  assert.equal(result.query.edit, undefined)
  assert.deepEqual(book.dayOrigin(result.query.source, result.query.back), { path: back, label: '返回目录' })
  assert.equal(book.focusKey(book.readDayFocus(result.query.focusType, result.query.focusId)), 'event:101')
  assert.equal(book.readDayFocus('photo', '1'), undefined)
  assert.equal(book.readDayFocus('event', '0'), undefined)
  for (const invalid of ['//search', '/search/x', '/login', 'https://example.com/search', ['/search']]) {
    assert.equal(book.dayOrigin('search', invalid), undefined)
  }
})

test('同日三类记录分批提取，后批可定位，检测中途变动，离场停止继续请求', async () => {
  const date = '2024-02-29'
  const mock = (day, query) => {
    assert.equal(day, date)
    assert.equal(query.pageSize, 100)
    const start = ((query.diaryPage || 1) - 1) * 100
    const diaries = Array.from({ length: Math.min(100, 203 - start) }, (_, i) => ({
      date, id: String(start + i + 1), type: 'diary',
    }))
    return {
      diaries, studyRecords: [], events: [{ type: 'event', id: '1', date }],
      pagination: { diary: { pages: 3, total: 203 }, study: { pages: 0, total: 0 }, event: { pages: 1, total: 1 } },
    }
  }
  let prefix
  const rows = await book.daySummaries(date, {}, mock, () => true, first => { prefix = first })
  assert.deepEqual(prefix, rows.slice(0, 101))
  assert.equal(rows.length, 204)
  assert.equal(book.focusKey(rows[203]), 'diary:203')
  let reads = 0
  await book.daySummaries(date, {}, (...args) => { reads++; return mock(...args) }, () => reads < 2)
  assert.equal(reads, 2)
  await assert.rejects(book.daySummaries(date, {}, (d, q) => {
    const batch = mock(d, q)
    if (q.diaryPage === 2) batch.diaries.pop()
    return batch
  }, () => true), /刚刚变动/)
})

test('横向短促滑动可以翻页，纵向阅读、慢选文字和轻触不翻页', () => {
  assert.equal(book.swipeStep(-85, 16, 250), 1)
  assert.equal(book.swipeStep(100, -4, 410), -1)
  assert.equal(book.swipeStep(100, 70, 200), 0)
  assert.equal(book.swipeStep(-30, 10, 120), 0)
  assert.equal(book.swipeStep(120, 5, 820), 0)
})

test('书页目录按年月升序统计天数并定位每月第一天', async () => {
  const { catalogChapters } = await server.ssrLoadModule('/src/modules/library/catalog.ts')
  const chapters = catalogChapters(['2022-01-03', '2024-02-28', '2024-02-29', '2024-06-02', '2026-06-24'])
  assert.deepEqual([...chapters.keys()], ['2022', '2024', '2026'])
  assert.equal(chapters.get('2024').days, 3)
  assert.equal(chapters.get('2024').latest, '2024-06-02')
  assert.equal(chapters.get('2024').months.get('2024-02'), '2024-02-28')
  assert.equal(catalogChapters([]).size, 0)
})

test('月份定位按自然月闭区间取数，覆盖闰日与年末', async () => {
  const { chapterRange } = await server.ssrLoadModule('/src/modules/library/library.ts')
  assert.deepEqual(chapterRange('2024-02'), { from: '2024-02-01', to: '2024-02-29' })
  assert.deepEqual(chapterRange('2025-12'), { from: '2025-12-01', to: '2025-12-31' })
  assert.equal(chapterRange('2026-13'), undefined)
})

test('旧日记入口只带回列表条件，并按记录库页长定位', async () => {
  const { diaryCatalog, diaryOrigin } = await server.ssrLoadModule('/src/modules/library/diaryLinks.ts')
  const { readScope } = await server.ssrLoadModule('/src/modules/search/scope.ts')
  const scope = { from: '2026-01-02', to: '2026-01-31', stageId: '98' }
  const legacy = diaryCatalog({ ...scope, keyword: '一月', page: '3', draft: 'other', item: 'event-5' })
  assert.deepEqual(legacy, { name: 'library', query: { ...scope, types: 'diary', q: '一月', page: 2 } })
  assert.deepEqual(readScope(legacy.query), scope)
  assert.deepEqual(readScope({ from: '2026-02-30', stageId: '0' }),
    { from: undefined, to: undefined, stageId: undefined })
  const fromSearch = '/search?q=雨&types=diary&page=3'
  assert.deepEqual(diaryOrigin({ fromSearch }, '2026-01-03'), { source: 'search', back: fromSearch })
  assert.equal(diaryOrigin({ fromSearch: '/search-fake' }, '2026-01-03').back, undefined)
  const fromDay = '/timeline/day/2026-01-03?source=catalog&back=/manage/library&draft=x'
  assert.deepEqual(diaryOrigin({ fromDay }, '2026-01-03'), { source: 'catalog', back: '/manage/library' })
})

test('记录库的区间筛选排除知识笔记和独立照片，保留阶段及手动指定的类型', async () => {
  const { scopedParams } = await server.ssrLoadModule('/src/modules/library/library.ts')
  const scope = { stageId: '9', to: '2026-01-31' }
  assert.deepEqual(scopedParams('照片', 'diary', scope), { q: '照片', types: 'diary', ...scope, pageSize: 20 })
  assert.deepEqual(scopedParams('', '', scope).types.split(',').sort(), ['diary', 'event', 'study'])
  assert.throws(() => scopedParams('', 'note', scope))
})

test('目录先排满左页，同月的右页仍保留月份，末尾不足一页不拆栏', async () => {
  const { indexLeaves } = await server.ssrLoadModule('/src/modules/yearbook/indexLeaves.ts')
  const rows = ['06-24', '06-23', '06-22', '06-21', '06-20', '06-19', '06-18']
    .map(date => ({ date: '2026-' + date }))
  const layout = items => indexLeaves(items, 150, 40, 30, () => true)
  const leaves = layout(rows)
  assert.deepEqual(leaves.map(leaf => leaf.start), [0, 3, 6])
  assert.deepEqual(leaves.flatMap(leaf => leaf.rows), rows)
  assert.equal(layout(rows.slice(0, 2)).length, 1)
  assert.deepEqual(layout([]), [])
})

test('跨月和同日展开按剩余高度分页，单日超长仍逐条可达', async () => {
  const { indexLeaves } = await server.ssrLoadModule('/src/modules/yearbook/indexLeaves.ts')
  const rows = ['06-01', '05-23', '05-23', '05-22', '05-21'].map(date => ({ date: '2026-' + date }))
  const layout = visible => indexLeaves(rows, 150, 40, 30, visible)
  assert.deepEqual(layout(() => true).map(leaf => leaf.start), [0, 1, 4])
  assert.deepEqual(layout(row => row !== rows[2]).map(leaf => leaf.start), [0, 3])
  const day = Array.from({ length: 8 }, (_, id) => ({ id, date: '2026-06-01' }))
  const leaves = indexLeaves(day, 150, 40, 30, () => true)
  assert.deepEqual(leaves.map(leaf => leaf.start), [0, 3, 6])
  assert.deepEqual(leaves.flatMap(leaf => leaf.rows), day)
})

test('正文续页按整幅纸张计数，半幅留白、分栏间距和小数像素不产生空白页', () => {
  assert.equal(book.daySpreadCount(0, 0, 60), 1)
  assert.equal(book.daySpreadCount(1001, 1000.6, 60), 1)
  assert.equal(book.daySpreadCount(1530, 1000, 60), 2)
  assert.equal(book.daySpreadCount(2060, 1000, 60), 2)
  assert.equal(book.daySpreadCount(2590, 1000, 60), 3)
  assert.equal(book.daySpreadCount(1220, 368, 58), 3)
})

test('书页正序跨批排满，保留同日篇目顺序，向前和向后翻都不遗漏', async () => {
  const { readCatalogWindow, recentBatches } = await server.ssrLoadModule('/src/modules/library/catalogWindow.ts')
  const { indexLeaves, previousLeaves } = await server.ssrLoadModule('/src/modules/yearbook/indexLeaves.ts')
  const groups = Array.from({ length: 155 }, (_, i) => {
    const date = new Date(Date.UTC(2025, 10, 1 + i)).toISOString().slice(0, 10)
    const count = i === 39 ? 43 : i % 6 ? 1 : 2
    return Array.from({ length: count }, (_, n) => ({ date, id: date + '-' + n }))
  })
  const ascending = groups.flat()
  const descending = [...groups].reverse().flat()
  const read = recentBatches(async page => ({
    page, pageSize: 20, total: descending.length, pages: Math.ceil(descending.length / 20),
    records: descending.slice((page - 1) * 20, page * 20),
  }))
  const jump = await readCatalogWindow(read, 1, ascending.findIndex(row => row.id.endsWith('-41')) + 1, false, 20)
  assert.deepEqual(jump.records.slice(0, 43), groups[39])
  const oldPage = await readCatalogWindow(read, 6, undefined, false, 20)
  assert.ok(oldPage.records.includes(descending[119]))
  assert.ok(oldPage.records.length > 20)
  for (const backward of [false, true]) {
    let position = backward ? ascending.length : 1
    let seen = []
    for (let i = 0; i < 40 && seen.length < ascending.length; i++) {
      const { offset, records } = await readCatalogWindow(read, 1, position, backward, 24)
      const visible = row => row.id.endsWith('-0')
      const leaves = (backward ? previousLeaves : indexLeaves)(records, 400, 38, 32, visible)
      const spread = backward ? leaves.slice(-2) : leaves.slice(0, 2)
      const rows = spread.flatMap(leaf => leaf.rows)
      assert.equal(offset + spread[0].start, backward ? position - rows.length : position - 1)
      assert.deepEqual(rows, ascending.slice(offset + spread[0].start, offset + spread[0].start + rows.length))
      seen = backward ? rows.concat(seen) : seen.concat(rows)
      position += backward ? -rows.length : rows.length
      if (seen.length < ascending.length) assert.ok(rows.filter(visible).length >= 16)
    }
    assert.deepEqual(seen, ascending)
  }
})

test('目录重试不会复用失败请求，也不会改写简洁版的倒序批次', async () => {
  const { readCatalogWindow, recentBatches } = await server.ssrLoadModule('/src/modules/library/catalogWindow.ts')
  let calls = 0
  const records = [{ date: '2026-03-06' }, { date: '2026-03-05' }]
  const read = recentBatches(async () => {
    if (!calls++) throw new Error('请求失败')
    return { page: 1, pageSize: 20, total: 2, pages: 1, records }
  })
  await assert.rejects(read(1))
  const spread = await readCatalogWindow(read, 1, 1, false, 12)
  assert.equal(spread.records[0].date, '2026-03-05')
  assert.equal((await read(1)).records[0].date, '2026-03-06')
  assert.equal(calls, 2)
})
