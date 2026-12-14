import assert from 'node:assert/strict'
import test from 'node:test'
import { createServer } from 'vite'
import { effectScope, nextTick, ref } from 'vue'

async function loadPreferences(t, storage) {
  const globals = {
    localStorage: storage,
    matchMedia: () => ({ matches: false, addEventListener() {} }),
    document: { createElement: () => ({}), documentElement: { classList: { toggle() {} } } },
  }
  for (const [key, value] of Object.entries(globals)) {
    const previous = Object.getOwnPropertyDescriptor(globalThis, key)
    Object.defineProperty(globalThis, key, { value, configurable: true })
    t.after(() => {
      if (previous) Object.defineProperty(globalThis, key, previous)
      else delete globalThis[key]
    })
  }
  const server = await startTestServer(t)
  const timeline = await server.ssrLoadModule('/src/modules/timeline/composables/useJourneyPreferences.ts')
  const reading = await server.ssrLoadModule('/src/shared/composables/useReadingLight.ts')
  return { timeline, reading, server }
}

test('落笔才点亮时间线，接管、离开和减少动效均可退出', async t => {
  const scope = effectScope()
  t.after(() => scope.stop())
  const { server, timeline } = await loadPreferences(t, { getItem: () => null, setItem() {} })
  const { useBookArrival } = await server.ssrLoadModule('/src/modules/timeline/composables/useBookArrival.ts')
  const events = new EventTarget()
  document.addEventListener = events.addEventListener.bind(events)
  document.removeEventListener = events.removeEventListener.bind(events)
  const cover = ref(true)
  const arrival = scope.run(() => useBookArrival(cover))

  arrival.print()
  arrival.contact()
  assert.equal(arrival.phase.value, 'printed')
  arrival.finishTurn()
  assert.equal(cover.value, false)
  assert.equal(arrival.phase.value, 'landing')
  arrival.contact()
  assert.equal(arrival.phase.value, 'awakening')
  arrival.reset()
  arrival.contact()
  assert.equal(arrival.phase.value, 'live')

  cover.value = true
  await nextTick()
  arrival.print()
  document.hidden = true
  events.dispatchEvent(new Event('visibilitychange'))
  assert.equal(cover.value, false)
  assert.equal(arrival.phase.value, 'live')
  document.hidden = false
  arrival.print()
  arrival.finishTurn()
  arrival.skip()
  arrival.contact()
  assert.equal(arrival.phase.value, 'live')
  arrival.print()
  arrival.finishTurn()
  timeline.journeyReduced.value = true
  await nextTick()
  assert.equal(arrival.phase.value, 'live')
  arrival.print()
  assert.equal(arrival.phase.value, 'live')
})

test('钢笔在实际曲线上落笔，横竖屏和靠边的节点都能折返且不越界', async t => {
  const server = await startTestServer(t)
  const { createStroke, lowerPen, writePen, strokeMs } = await server.ssrLoadModule(
    '/src/modules/yearbook/components/opening/penMotion.ts',
  )
  for (const sheet of [{ width: 1380, height: 625 }, { width: 360, height: 550 }]) {
    const route = x => sheet.height / 2 + 9 * Math.sin(x / 56)
    for (const x of [24, sheet.width / 2, sheet.width - 24]) {
      const node = { x, y: route(x) }
      const stroke = createStroke(sheet, node, 12, sheet.width - 12, route)
      assert.deepEqual(stroke(0), node)
      assert.deepEqual(lowerPen(sheet, node, 1), writePen(sheet, stroke, 0))
      assert.equal(stroke(.1).y, route(stroke(.1).x))
      for (let i = 0; i <= 100; i++) {
        const point = writePen(sheet, stroke, strokeMs * i / 100)
        assert.ok(point.x >= 0 && point.x <= sheet.width)
        assert.ok(point.y >= 0 && point.y <= sheet.height)
      }
    }
  }
})

test('水彩显影按笔迹先后展开，等距的左右两侧和下方留白不会随中心一起出现', async t => {
  const server = await startTestServer(t)
  const { createStroke, strokeMs } = await server.ssrLoadModule('/src/modules/yearbook/components/opening/penMotion.ts')
  const { createInkTiming } = await server.ssrLoadModule('/src/modules/timeline/components/opening/watercolor.ts')
  for (const sheet of [{ width: 1280, height: 560 }, { width: 360, height: 560 }]) {
    const node = { x: sheet.width / 2, y: sheet.height / 2 }
    const stroke = createStroke(sheet, node, 0, sheet.width, () => node.y)
    const at = createInkTiming(sheet, stroke, false)
    assert.equal(at(.5, .5), 0)
    assert.ok(at(.64, .5) < at(.36, .5))
    assert.ok(at(.84, .2) < at(.16, .2))
    assert.ok(at(.5, .83) > strokeMs * .77)
    assert.ok(at(.82, .8) < at(.12, .8))
    assert.ok(createInkTiming(sheet, stroke, true)(.5, .88) > at(.5, .88))
  }
})

test('湖畔四季、日记预览、照片天气和页边光影分别保存', async t => {
  const stored = new Map([
    ['mylife.timeline.scene', 'stars'],
    ['mylife.timeline.seasonalLake', 'off'],
    ['mylife.readingLight', 'lamp'],
  ])
  const { timeline, reading } = await loadPreferences(t, {
    getItem: key => stored.get(key) ?? null,
    setItem: (key, value) => stored.set(key, value),
  })
  assert.equal(timeline.timelineScene.value, 'stars')
  assert.equal(timeline.seasonalLake.value, false)
  assert.equal(reading.readingLight.value, 'lamp')
  timeline.setPreviewWeather(false)
  timeline.setSeasonalLake(true)
  timeline.setTimelineScene('city')
  reading.setReadingLight('off')
  assert.equal(stored.get('mylife.timeline.previewWeather'), 'off')
  assert.equal(stored.get('mylife.timeline.seasonalLake'), 'on')
  assert.equal(stored.get('mylife.timeline.scene'), 'city')
  assert.equal(stored.get('mylife.readingLight'), 'off')
  assert.equal(timeline.showWeatherMotion.value, true)
})

test('动态背景提示仅出现一次，关闭后保留场景、换季和照片天气', async t => {
  const stored = new Map()
  const { timeline } = await loadPreferences(t, {
    getItem: key => stored.get(key) ?? null,
    setItem: (key, value) => stored.set(key, value),
  })
  assert.equal(timeline.sceneMotionActive.value, true)
  assert.equal(timeline.takeSceneMotionHint(), true)
  assert.equal(timeline.takeSceneMotionHint(), false)
  assert.equal(stored.get('mylife.timeline.motionHintSeen'), '1')
  timeline.setSceneMotion(false)
  timeline.setTimelineScene('steps')
  assert.equal(timeline.sceneMotionActive.value, false)
  assert.equal(stored.get('mylife.timeline.sceneMotion'), 'off')
  assert.equal(timeline.timelineScene.value, 'steps')
  assert.equal(timeline.showWeatherMotion.value, true)
  assert.equal(timeline.showPreviewWeather.value, true)
  assert.equal(timeline.seasonalLake.value, true)
})

test('动态背景读取已存选择并尊重全局减少动效', async t => {
  const stored = new Map([['mylife.timeline.sceneMotion', 'off']])
  const { timeline } = await loadPreferences(t, {
    getItem: key => stored.get(key) ?? null,
    setItem: (key, value) => stored.set(key, value),
  })
  assert.equal(timeline.sceneMotionActive.value, false)
  assert.equal(timeline.takeSceneMotionHint(), false)
  timeline.setSceneMotion(true)
  timeline.journeyReduced.value = true
  assert.equal(timeline.sceneMotionActive.value, false)
  assert.equal(stored.get('mylife.timeline.sceneMotion'), 'on')
  timeline.journeyReduced.value = false
  assert.equal(timeline.sceneMotionActive.value, true)
  assert.equal(timeline.takeSceneMotionHint(), false)
})

test('禁止本地存储时仍可在本次访问切换场景与光影', async t => {
  function deny() { throw new Error('存储不可用') }
  const { timeline, reading } = await loadPreferences(t, { getItem: deny, setItem: deny })
  assert.equal(timeline.timelineScene.value, 'plain')
  assert.equal(reading.readingLight.value, 'auto')
  assert.equal(timeline.takeSceneMotionHint(), true)
  assert.equal(timeline.takeSceneMotionHint(), false)
  timeline.setSceneMotion(false)
  assert.equal(timeline.sceneMotionActive.value, false)
  timeline.setTimelineScene('lake')
  timeline.setSeasonalLake(false)
  reading.setReadingLight('window')
  assert.equal(timeline.timelineScene.value, 'lake')
  assert.equal(timeline.seasonalLake.value, false)
  assert.equal(reading.readingLight.value, 'window')
})

async function startTestServer(t) {
  const server = await createServer({
    server: { middlewareMode: true, ws: false, watch: null },
    optimizeDeps: { noDiscovery: true, include: [] },
    appType: 'custom',
  })
  t.after(() => server.close())
  return server
}

test('湖畔按年鉴月份改变景物，年份总览不指定季节', async t => {
  const server = await startTestServer(t)
  const { lakeMonth } = await server.ssrLoadModule('/src/modules/timeline/components/scenery/lakeCalendar.ts')
  for (const value of [undefined, 0, 13]) assert.equal(lakeMonth(value), undefined)
  for (let month = 1; month <= 12; month++) {
    const scene = lakeMonth(month)
    assert.ok(scene)
    const effects = [scene.petals, scene.fireflies, scene.leaves].filter(Boolean)
    assert.ok(effects.length <= 1, '同一月份不叠加多种粒子')
    if (scene.frost) assert.equal(effects.length, 0)
  }
  assert.ok(lakeMonth(4).flowers > lakeMonth(3).flowers)
  assert.ok(lakeMonth(7).fireflies > lakeMonth(6).fireflies)
  assert.ok(lakeMonth(11).leaves > lakeMonth(9).leaves)
  assert.ok(lakeMonth(11).maple < lakeMonth(10).maple)
  assert.ok(lakeMonth(1).frost > lakeMonth(2).frost)
})

test('花下石阶按视口留出左侧天空，在窄屏保持花叶比例', async t => {
  const server = await startTestServer(t)
  const { canopyLayout } = await server.ssrLoadModule('/src/modules/timeline/components/scenery/steps/canopy.ts')
  for (const [width, height] of [[358, 625], [320, 720], [768, 560], [1252, 618], [1520, 646]]) {
    const branch = canopyLayout(width, height)
    const visible = 1 - (branch.left + branch.width * .03) / width
    assert.ok(visible >= .55 && visible <= .65)
    assert.ok(branch.left + branch.width > width)
    assert.ok(branch.top < 0 && branch.top + branch.height < height * .25)
    if (width < height) assert.ok(Math.abs(branch.height / branch.width - .195) < .001)
  }
})

test('花枝转动时云纹留在原位，枝后补色不残留原来的枝条', async t => {
  const server = await startTestServer(t)
  const { separateCanopy } = await server.ssrLoadModule('/src/modules/timeline/components/scenery/steps/canopy.ts')
  for (const sky of [[166, 203, 245], [80, 74, 110]]) {
    const width = 40, height = 32
    const pixels = new Uint8ClampedArray(width * height * 4)
    for (let i = 0; i < pixels.length; i += 4) pixels.set([...sky, 255], i)
    const branch = (10 * width + 22) * 4
    const cloud = (27 * width + 4) * 4
    const cloudColor = [164, 156, 157, 255]
    pixels.set([69, 49, 56, 255], branch)
    pixels.set(cloudColor, cloud)
    const backdrop = separateCanopy(pixels, width, height)
    assert.deepEqual([...pixels.slice(branch, branch + 4)], [69, 49, 56, 255])
    assert.deepEqual([...backdrop.slice(branch, branch + 4)], [...sky, 255])
    assert.deepEqual([...backdrop.slice(cloud, cloud + 4)], cloudColor)
    assert.equal(pixels[cloud + 3], 0)
    assert.equal(pixels[3], 0)
  }
})

test('花下石阶的保存与四季分界，年份视图固定春景', async t => {
  const stored = new Map([['mylife.timeline.scene', 'steps']])
  const { timeline } = await loadPreferences(t, {
    getItem: key => stored.get(key),
    setItem: (key, value) => stored.set(key, value),
  })
  assert.equal(timeline.timelineScene.value, 'steps')
  timeline.setTimelineScene('lake')
  timeline.setTimelineScene('steps')
  assert.equal(stored.get('mylife.timeline.scene'), 'steps')
  const server = await startTestServer(t)
  const { seasonForMonth } = await server.ssrLoadModule('/src/modules/timeline/components/scenery/steps/wind.ts')
  assert.equal(seasonForMonth(), 'spring')
  assert.deepEqual(Array.from({ length: 12 }, (_, i) => seasonForMonth(i + 1)), [
    'winter', 'winter', 'spring', 'spring', 'spring', 'summer',
    'summer', 'summer', 'autumn', 'autumn', 'autumn', 'winter',
  ])
})

test('花下石阶按画面位移起风，反向有惯性，停下后衰减，缩放不触发', async t => {
  const server = await startTestServer(t)
  const { travel, HillsideWind } = await server.ssrLoadModule('/src/modules/timeline/components/scenery/steps/wind.ts')
  const from = { center: 21, scale: 10 }
  assert.equal(travel(from, { center: 31, scale: 10 }), -100)
  assert.equal(travel(from, { center: 1, scale: 11 }), 0)
  assert.equal(travel(from, { center: -400, scale: 10 }), 200)
  const wind = new HillsideWind()
  wind.advance(200, .04, 0)
  assert.equal(wind.gust, 1)
  assert.ok(wind.sway > 0 && wind.sway < 1)
  wind.advance(-200, .04, .04)
  assert.ok(wind.gust < 0 && wind.sway > 0)
  for (let i = 2; i < 90; i++) wind.advance(0, .04, i * .04)
  assert.ok(Math.abs(wind.gust) < .001 && Math.abs(wind.sway) < .35)
})
