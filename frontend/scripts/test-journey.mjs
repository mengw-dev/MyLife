import test from 'node:test'
import assert from 'node:assert/strict'
import { readFile } from 'node:fs/promises'
import ts from 'typescript'

// Load pure TS math without adding a test framework/runtime to the production application.
const source = await readFile(new URL('../src/modules/timeline/utils/journeyTime.ts', import.meta.url), 'utf8')
const compiled = ts.transpileModule(source, { compilerOptions: { target: ts.ScriptTarget.ES2022, module: ts.ModuleKind.ES2022 } }).outputText
const time = await import(`data:text/javascript;base64,${Buffer.from(compiled).toString('base64')}`)

test('calendar days preserve leap days and reject invalid dates at business boundaries', () => {
  for (const date of ['1000-01-01', '2024-02-29', '2024-03-10', '2024-11-03', '9999-12-31']) assert.equal(time.dateKey(time.dayNumber(date)), date)
  for (const date of ['2023-02-29', '2024-02-30', '2024-13-01', '2024-00-01', '0999-01-01', '2024-2-01']) assert.ok(Number.isNaN(time.dayNumber(date)))
  const february = time.period(time.dayNumber('2024-02-15'), 'month')
  assert.equal(february.end - february.start, 29)
  assert.equal(time.dayNumber('2024-03-11') - time.dayNumber('2024-03-10'), 1)
})

test('zoom keeps an off-center pointer date fixed throughout intermediate scales', () => {
  for (const width of [320, 1366, 1920]) for (const pointer of [30, width * .32, width - 30]) {
    const camera = { center: time.dayNumber('2023-04-16') + .375, scale: .65 }
    const anchor = time.timeAt(pointer, camera, width)
    for (const scale of [.4, 1.2, 3.5, 12, 32, 80, 100]) {
      const next = time.anchoredZoom(camera, scale, pointer, width)
      assert.ok(Math.abs(time.screenX(anchor, next, width) - pointer) < .000001)
    }
  }
})

test('长卷按层级留白，年月概览不占正文日期，空书从今天起笔', () => {
  const empty = time.journeyRange('2026-12-17')
  assert.equal(time.dateKey(empty.firstDay), '2026-12-17')
  assert.equal(time.dateKey(empty.lastDay), '2026-12-24')
  const range = time.journeyRange('2026-12-17', '2019-01-01', '2024-12-01', '2022-04-10', '2024-02-25')
  assert.deepEqual([range.firstYear, range.lastYear], [2019, 2025])
  assert.equal(time.dateKey(range.firstMonth), '2019-01-01')
  assert.equal(time.dateKey(range.lastMonth), '2025-02-01')
  assert.equal(time.dateKey(range.firstDay), '2022-04-10')
  assert.equal(time.dateKey(range.lastDay), '2024-03-03')
  const profiles = time.journeyRange('2026-12-17', '2011-05-01', '2018-11-01', null, null)
  assert.equal(time.dateKey(profiles.firstDay), '2026-12-17')
  assert.equal(time.dateKey(profiles.lastMonth), '2019-01-01')
  const extreme = time.journeyRange('2026-12-17', '1000-01-01', '9999-12-31')
  assert.equal(extreme.lastDay, time.MAX_DAY)
  assert.equal(time.dateKey(extreme.lastMonth), '9999-12-01')
  assert.equal(extreme.lastYear, 9999)
})

test('越界定位、拖动后首末节点仍能居中，屏幕不生成范围外的刻度', () => {
  const range = time.journeyRange('2026-12-17', '2023-09-20', '2026-12-13')
  for (const width of [350, 1360]) {
    for (const [scale, end] of [[.45, '2027-01-01'], [4, '2027-02-01'], [80, '2026-12-20']]) {
      const left = time.constrain({ center: time.dayNumber('1709-07-01'), scale }, width, range)
      const right = time.constrain({ center: time.MAX_DAY, scale }, width, range)
      assert.equal(left.center, time.levelBounds(range, time.detailLevel(scale)).start)
      assert.equal(time.dateKey(right.center), end)
      for (const camera of [left, right]) {
        const ticks = time.visibleTicks(camera, width, range)
        assert.ok(ticks.some(t => t.day === camera.center && t.level === time.detailLevel(scale)))
        for (const tick of ticks) {
          const { start, end } = time.levelBounds(range, tick.level)
          assert.ok(tick.day >= start && tick.day <= end)
        }
      }
    }
  }
})

test('日期定位在窄屏与年鉴边界保持日层，普通日期也可点击', () => {
  const recorded = time.journeyRange('2026-12-17')
  for (const width of [286, 288, 356, 1360]) {
    for (const key of ['1900-01-01', '2024-02-29', '2027-12-31']) {
      const range = time.includeVisit(recorded, time.dayNumber(key), 'day')
      assert.equal(time.dateKey(recorded.firstDay), '2026-12-17')
      const camera = time.constrain(time.cameraForDate(time.dayNumber(key), width), width, range)
      assert.equal(time.detailLevel(camera.scale), 'day')
      assert.equal(time.dateKey(camera.center), key)
      assert.ok(time.visibleTicks(camera, width, range).find(t => t.key === key).labelOpacity > .2)
    }
  }
})

test('calendar bounds and minimum scale keep the whole viewport within allowed time', () => {
  for (const center of [time.MIN_DAY - 5000, time.MIN_DAY, time.MAX_DAY, time.MAX_DAY + 5000]) {
    const c = time.constrain({ center, scale: .0001 }, 3840)
    assert.ok(time.timeAt(0, c, 3840) >= time.MIN_DAY - .000001)
    assert.ok(time.timeAt(3840, c, 3840) <= time.MAX_DAY + .000001)
    assert.ok(3840 / c.scale <= 366 * 200 + .001)
  }
})

const estimateLabelWidth = (text, size) => [...text].reduce((sum, c) => sum + size * (c.charCodeAt(0) > 255 ? 1 : .6), 0)
test('labels keep their lane and font across interaction thresholds', () => {
  for (const scale of [2.49,2.5,2.51,31.99,32,32.01,41.99,42,42.01,60,60.01]) {
    const camera = { center: time.dayNumber('2024-01-01'), scale }
    const labels = time.layoutLabels(time.visibleTicks(camera,1366),camera,1366,500,estimateLabelWidth)
    for (const label of labels) {
      const lane = label.y - time.pathY(label.day,scale,500)
      assert.ok(Math.abs(lane - (label.level==='year'?-62:label.level==='month'?46:-38))<.0001)
      assert.equal(label.fontSize,label.level==='year'?28:label.level==='month'?20:17)
    }
  }
})

test('cross-year/date labels with readable opacity never overlap', () => {
  for (const width of [320,390,1366,1920]) for (const center of ['2024-01-01','2024-02-29']) {
    for (let scale=1.4;scale<=80;scale+=.23) {
      const camera={center:time.dayNumber(center),scale}
      const labels=time.layoutLabels(time.visibleTicks(camera,width),camera,width,500,estimateLabelWidth).filter(t=>t.labelOpacity>.05)
      for(let a=0;a<labels.length;a++) for(let b=a+1;b<labels.length;b++) {
        const x=labels[a],y=labels[b]
        assert.ok(Math.abs(x.x-y.x)>=(x.width+y.width)/2 || Math.abs(x.y-y.y)>=(x.height+y.height)/2,`${center}, ${width}, ${scale}: ${x.key}/${y.key}`)
      }
    }
  }
})

test('daily labels fade in gradually and cross-year context describes both sides', () => {
  const day=time.dayNumber('2024-01-02')
  const labelOpacityAtScale=scale=>time.visibleTicks({center:day,scale},1366).find(t=>t.key==='2024-01-02').labelOpacity
  assert.equal(labelOpacityAtScale(42),0)
  assert.ok(labelOpacityAtScale(60)>0 && labelOpacityAtScale(60)<1)
  assert.ok(Math.abs(labelOpacityAtScale(60.01)-labelOpacityAtScale(60))<.002)
  assert.match(time.viewportCaption({center:day,scale:40},1366),/2023.*2024/)
})

test('visible ticks stay bounded, unique and valid across all zoom scales', () => {
  for (const width of [320, 1366, 3840]) for (const scale of [.4, 1.6, 2.5, 12, 20, 32, 60, 100]) {
    const camera = time.constrain({ center: time.dayNumber('2024-02-29'), scale }, width)
    const ticks = time.visibleTicks(camera, width)
    assert.ok(ticks.length < 400, `${ticks.length} ticks at ${width}/${scale}`)
    assert.equal(new Set(ticks.map(t => t.level + t.key)).size, ticks.length)
    for (const tick of ticks) { assert.ok(tick.opacity >= 0 && tick.opacity <= 1); assert.ok(tick.day >= time.MIN_DAY && tick.day <= time.MAX_DAY) }
  }
})

test('coarse and fine labels blend rather than replace the scene at a threshold', () => {
  const ticks = time.visibleTicks({ center: time.dayNumber('2024-02-15'), scale: 2.5 }, 1366)
  assert.ok(ticks.some(t => t.level === 'year' && t.opacity > 0))
  assert.ok(ticks.some(t => t.level === 'month' && t.opacity > 0 && t.opacity < 1))
  const a = time.pathY(time.dayNumber('2024-02-15'), 20, 400)
  const b = time.pathY(time.dayNumber('2024-02-15'), 20.001, 400)
  assert.ok(Math.abs(a - b) < .01)
})

test('route periods validate calendar parameters before building a camera', () => {
  for (const [year, month] of [['10000', '1'], ['999', '1'], ['2025', '13'], ['2025', '1.5'], ['2025', ['2']], ['2e3', '1']]) {
    assert.equal(time.cameraForRoutePeriod(year, month, NaN, 900), null)
  }
  const sparse = time.journeyRange('2026-12-17', '2024-02-29', '2024-02-29')
  const sparseMonth = time.cameraForRoutePeriod('2024', '02', NaN, 900, sparse)
  assert.equal(time.dateKey(sparseMonth.center), '2024-02-29')
  const outside = time.cameraForRoutePeriod('2023', '01', NaN, 900, sparse)
  assert.equal(time.dateKey(outside.center).slice(0, 7), '2023-01')
  const edge = time.cameraForRoutePeriod('1000', '01', time.MIN_DAY, 900, sparse)
  assert.equal(time.anchoredZoom(edge, 40, 450, 900, time.includeVisit(sparse, time.MIN_DAY, 'day')).center, time.MIN_DAY)
  const camera = time.cameraForRoutePeriod('2024', '02', NaN, 900)
  assert.equal(time.dateKey(camera.center), '2024-02-15')
  const legacy = time.dayNumber('2025-08-12')
  assert.equal(time.cameraForRoutePeriod('2025', undefined, legacy, 900).center, legacy)
})

test('normal zoom keeps years legible while overview links can still show a lifetime', () => {
  for (const width of [320, 768, 1440]) {
    const scale = time.interactiveScale(.65, .01, width)
    assert.ok(width / scale <= 365.25 * 12 + .01)
    assert.ok(scale * 365.25 >= 95.99)
    const wide = width / (365 * 85)
    assert.equal(time.interactiveScale(wide, .5, width), wide)
    assert.equal(time.interactiveScale(wide, 1.1, width), wide * 1.1)
  }
})

test('wide overview does not produce sharp zigzags between adjacent path samples', () => {
  for (const width of [320, 1440]) for (const years of [12, 50, 100, 200]) {
    const scale = width / (365.25 * years)
    const at = x => time.pathY(time.dayNumber('2024-01-01') + x / scale, scale, 480)
    for (let x = 12; x < width; x += 12) {
      assert.ok(Math.abs(at(x - 12) + at(x + 12) - 2 * at(x)) < 10)
    }
  }
})

test('adjacent years keep readable labels at the ordinary zoom limit', () => {
  for (const width of [320, 390, 1024, 1360, 1520]) {
    const camera = { center: time.dayNumber('2024-01-01'), scale: time.interactiveScale(.65, .01, width) }
    const ticks = time.visibleTicks(camera, width)
    const labels = time.layoutLabels(ticks, camera, width, 480, estimateLabelWidth)
    for (const year of ['2023','2024','2025']) {
      assert.ok(labels.find(label => label.key === year)?.labelOpacity > .95, width + '/' + year)
    }
  }
})

test('overview includes both year markers even when the first diary starts in September', () => {
  for (const width of [320, 390, 1360]) {
    const camera = time.overviewCamera(time.dayNumber('2022-09-04'), time.dayNumber('2026-06-24'), width)
    assert.ok(time.screenX(time.dayNumber('2022-01-01'), camera, width) >= 50)
    assert.ok(time.screenX(time.dayNumber('2026-01-01'), camera, width) <= width - 50)
  }
})

test('overview recalculates January markers if margins take a month view into year mode', () => {
  const first = time.dayNumber('2023-12-31')
  const last = time.dayNumber('2024-12-01')
  const camera = time.overviewCamera(first, last, 1060)
  assert.equal(time.detailLevel(camera.scale), 'year')
  assert.ok(time.screenX(time.dayNumber('2023-01-01'), camera, 1060) >= 81)
  assert.ok(time.screenX(time.dayNumber('2024-01-01'), camera, 1060) <= 979)
})
