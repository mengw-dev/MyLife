import assert from 'node:assert/strict'
import { after, before, test } from 'node:test'
import { effectScope, nextTick, ref } from 'vue'
import { createServer } from 'vite'

let server, useBookArrival, reducedMotion, starFlight, liftStar, returnStar, dryField, wakeField, liftMs, releaseMs
let coverCrop, paperResolution, writePaperPixels
const previousDocument = globalThis.document
const previousMatchMedia = globalThis.matchMedia
const emblem = { x: 112, y: 151, radius: 6 }

before(async () => {
  server = await createServer({
    configFile: 'vite.config.ts',
    server: { middlewareMode: true, ws: false, watch: null },
    appType: 'custom',
    optimizeDeps: { noDiscovery: true, include: [] },
  })
  globalThis.document = new EventTarget()
  document.documentElement = { classList: { toggle() {} } }
  globalThis.matchMedia = () => Object.assign(new EventTarget(), { matches: false })
  ;({ reducedMotion } = await server.ssrLoadModule('/src/shared/composables/useMotionPreference.ts'))
  ;({ useBookArrival } = await server.ssrLoadModule('/src/modules/timeline/composables/useBookArrival.ts'))
  ;({ starFlight, liftStar, returnStar, dryField, wakeField, liftMs, releaseMs } = await server.ssrLoadModule('/src/modules/timeline/components/opening/starlightTiming.ts'))
  ;({ coverCrop, paperResolution, writePaperPixels } = await server.ssrLoadModule(
    '/src/modules/timeline/components/opening/paperImpression.ts',
  ))
})
after(async () => {
  await server?.close()
  if (previousDocument === undefined) delete globalThis.document
  else globalThis.document = previousDocument
  if (previousMatchMedia === undefined) delete globalThis.matchMedia
  else globalThis.matchMedia = previousMatchMedia
})

function opening(t) {
  const doc = new EventTarget()
  doc.documentElement = document.documentElement
  const previous = globalThis.document
  globalThis.document = doc
  const scope = effectScope()
  t.after(() => {
    scope.stop()
    globalThis.document = previous
    reducedMotion.value = false
  })
  const cover = ref(true)
  const arrival = scope.run(() => useBookArrival(cover))
  return { cover, arrival, doc, scope }
}

test('同一颗星从图章展开，翻页完成后才允许落入节点并显影', t => {
  const { cover, arrival } = opening(t)
  const phase = () => arrival.phase.value
  assert.equal(phase(), 'covered')
  arrival.print(emblem)
  assert.equal(phase(), 'printed')
  assert.equal(arrival.source.value, emblem)
  arrival.land()
  assert.equal(phase(), 'printed')
  assert.equal(cover.value, true)
  arrival.finishTurn()
  assert.equal(cover.value, false)
  assert.equal(phase(), 'flight')
  arrival.land()
  assert.equal(phase(), 'awakening')
  arrival.reset()
  assert.equal(phase(), 'live')
  assert.equal(arrival.source.value, undefined)
  cover.value = true
  assert.equal(phase(), 'covered')
})

test('提前接管后，过期的翻页完成和落地事件不能再次唤醒', t => {
  const { cover, arrival } = opening(t)
  arrival.print(emblem)
  arrival.skip()
  arrival.finishTurn()
  arrival.land()
  arrival.print(emblem)
  assert.equal(cover.value, false)
  assert.equal(arrival.phase.value, 'live')
  assert.equal(arrival.source.value, undefined)
})

test('后台中止飞行，离开页面后不再接收旧文档事件', t => {
  const { cover, arrival, doc, scope } = opening(t)
  arrival.print(emblem)
  arrival.finishTurn()
  doc.hidden = true
  doc.dispatchEvent(new Event('visibilitychange'))
  assert.equal(arrival.phase.value, 'live')
  cover.value = true
  arrival.print(emblem)
  scope.stop()
  doc.dispatchEvent(new Event('visibilitychange'))
  assert.equal(cover.value, true)
  assert.equal(arrival.phase.value, 'printed')
})

test('翻页途中启用减少动效，立即返回可交互时间线', async t => {
  const { cover, arrival } = opening(t)
  arrival.print(emblem)
  reducedMotion.value = true
  await nextTick()
  assert.equal(cover.value, false)
  assert.equal(arrival.phase.value, 'live')
  assert.equal(arrival.source.value, undefined)
})

test('星星从实际图章的位置抬升，最终落在任一侧的真实目标', () => {
  const sheet = { width: 1063, height: 506 }
  for (const target of [{ x: 62.75, y: 243.75 }, { x: 715.5, y: 259.32 }]) {
    const first = starFlight(emblem, target, sheet, 0)
    assert.deepEqual([first.x, first.y, first.radius], [emblem.x, emblem.y, emblem.radius])
    assert.ok(starFlight(emblem, target, sheet, .3).y < emblem.y)
    const last = starFlight(emblem, target, sheet, 1)
    assert.ok(Math.abs(last.x - target.x) < 1e-9 && Math.abs(last.y - target.y) < 1e-9)
    assert.ok(last.radius > 0)
  }
})

test('纸面裁切使用原背景的覆盖比例及偏移，大屏缓存的尺寸有上限', () => {
  assert.deepEqual(coverCrop(300, 200, 800, 400, .5, .6), { x: -50, y: 0, width: 400, height: 200 })
  assert.deepEqual(coverCrop(400, 150, 800, 400, .5, .6), { x: 0, y: -30, width: 400, height: 200 })
  const { width, height } = paperResolution({ width: 3600, height: 1800 })
  assert.ok(width <= 1024 && width * height <= 391000)
  assert.ok(Math.abs(width / height - 2) < .01)
})

function printRow(values, lo, hi) {
  const data = new Uint8ClampedArray(values.length * 4)
  writePaperPixels({ width: values.length, height: 1, data }, Float32Array.from(values), lo, hi)
  return data.filter((_, i) => i % 4 === 1)
}

test('夜景的细枝在同色背景上可辨，强边缘和草木暗部仍保留纸色', () => {
  const night = printRow([90, 80, 90], 60, 90)
  const day = printRow([210, 200, 210], 90, 210)
  const blank = printRow([0, 0, 0], 0, 0)
  const flatNight = printRow([80, 80, 80], 60, 90)
  const flatDay = printRow([200, 200, 200], 90, 210)
  const nightEdge = flatNight[1] - night[1]
  const dayEdge = flatDay[1] - day[1]
  assert.ok(nightEdge > dayEdge && dayEdge > 0)
  assert.ok(night[1] < day[1] && day[1] < blank[1])
  assert.ok(printRow([255, 0, 255], 0, 255)[1] > 155)
  assert.equal(printRow([90, 90, 90], 60, 90)[1], blank[1])
})

test('纸面边缘不跨行取样，缺少风景时仅保留纸纹', () => {
  const image = { width: 2, height: 2, data: new Uint8ClampedArray(16) }
  writePaperPixels(image, Float32Array.of(90, 90, 60, 90), 60, 90)
  const corner = image.data.slice(4, 8)
  writePaperPixels(image, new Float32Array(4), 255, 0)
  assert.deepEqual(image.data.slice(4, 8), corner)
  assert.equal(image.data[15], 255)
})

test('局部显色与实际落点、路径及前景层级有关，并保持纹理稳定', () => {
  const sheet = { width: 1000, height: 500 }
  const arrival = wakeField(sheet, { x: 210, y: 245 }, x => 225 + x / 10)
  assert.equal(arrival(230, 260), arrival(230, 260))
  assert.ok(arrival(220, 250) < arrival(940, 250))
  assert.ok(arrival(220, 250) < arrival(220, 470))
  const another = wakeField(sheet, { x: 790, y: 275 }, x => 225 + x / 10)
  assert.ok(another(220, 250) > arrival(220, 250))
})

test('合书等待纸面和星星归位，停在封面后仍可重新开卷', t => {
  const { arrival, cover } = opening(t)
  arrival.skip()
  arrival.returnToCover()
  assert.equal(arrival.phase.value, 'preparing')
  arrival.dry()
  assert.equal(arrival.phase.value, 'preparing')
  arrival.lift(emblem)
  assert.equal(arrival.phase.value, 'lifting')
  arrival.returnStar()
  assert.equal(arrival.phase.value, 'lifting')
  arrival.dry()
  assert.equal(arrival.phase.value, 'drying')
  arrival.returnStar()
  assert.equal(arrival.phase.value, 'returning')
  arrival.land()
  assert.equal(arrival.phase.value, 'covered')
  assert.equal(cover.value, true)
  assert.equal(arrival.source.value, undefined)
  arrival.print(emblem)
  arrival.finishTurn()
  assert.equal(arrival.phase.value, 'flight')
})

test('合书中断后不接受迟到事件，减少动效时直接回封面', async t => {
  const { arrival, doc } = opening(t)
  arrival.skip()
  arrival.returnToCover()
  doc.hidden = true
  doc.dispatchEvent(new Event('visibilitychange'))
  arrival.lift(emblem)
  arrival.dry()
  arrival.returnStar()
  arrival.land()
  assert.equal(arrival.phase.value, 'covered')
  doc.hidden = false
  arrival.skip()
  reducedMotion.value = true
  await nextTick()
  arrival.returnToCover()
  assert.equal(arrival.phase.value, 'covered')
})

test('星星从当前节点抬起，悬停和归位的轨迹连续且与扉页图案对齐', () => {
  for (const sheet of [{ width: 1180, height: 480 }, { width: 344, height: 580 }]) {
    const node = { x: sheet.width * .62, y: sheet.height * .5 }
    const start = liftStar(node, sheet, 0)
    assert.deepEqual([start.x, start.y], [node.x, node.y])
    assert.ok(liftStar(node, sheet, releaseMs / liftMs).y < node.y - 10)
    const hover = liftStar(node, sheet, 1)
    const depart = returnStar(node, emblem, sheet, 0)
    assert.deepEqual([hover.x, hover.y, hover.radius], [depart.x, depart.y, depart.radius])
    const end = returnStar(node, emblem, sheet, 1)
    assert.ok(Math.hypot(end.x - emblem.x, end.y - emblem.y) < .001)
    assert.equal(end.radius, emblem.radius)
  }
})

test('合书由选中位置最先露纸，向两侧和上下扩散，边界保留纸纹差异', () => {
  const sheet = { width: 1200, height: 500 }
  for (const x of [240, 600, 880]) {
    const dry = dryField(sheet, { x, y: 250 }, () => 250)
    assert.equal(dry(x, 250), 0)
    assert.ok(dry(x, 250) < dry(x, 10) && dry(x, 250) < dry(x, 490))
    assert.ok(dry(x - 50, 250) < dry(0, 250))
    assert.ok(dry(x + 50, 250) < dry(1200, 250))
    assert.notEqual(dry(x - 180, 250), dry(x + 180, 250))
    assert.equal(dry(500, 300), dry(500, 300))
  }
})
