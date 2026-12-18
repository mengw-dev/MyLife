import assert from 'node:assert/strict'
import { after, before, test } from 'node:test'
import { createServer } from 'vite'

let server, turnPlan, turnAngle, paperDepth, sealPlacement
before(async () => {
  server = await createServer({
    server: { middlewareMode: true, ws: false, watch: null },
    appType: 'custom',
    optimizeDeps: { noDiscovery: true, include: [] },
  })
  ;({ turnPlan, turnAngle, paperDepth } = await server.ssrLoadModule('/src/modules/yearbook/turnGeometry.ts'))
  ;({ sealPlacement } = await server.ssrLoadModule('/src/modules/yearbook/bookSeal.ts'))
})
after(() => server.close())

test('整叠纸只过脊一次，方向由日期决定，远跳限制总时长', () => {
  let previous = 0
  for (const count of [1, 7, 30, 100, 500, 1385, 90000]) {
    const plan = turnPlan(count)
    assert.equal(plan.count, count)
    assert.ok(plan.duration >= previous && plan.duration <= 1160)
    previous = plan.duration
    assert.deepEqual(turnPlan(-count), { ...plan, forward: false })
  }
  assert.equal(turnPlan(0).duration, 0)
  assert.equal(turnAngle(0), 0)
  assert.equal(turnAngle(.5), 90)
  assert.equal(turnAngle(1), 180)
  for (let i = 1; i <= 100; i++) assert.ok(turnAngle(i / 100) > turnAngle((i - 1) / 100))
})

test('同样的第 50 页，两册左侧纸厚相同，右侧相差 940 页', () => {
  const edges = (p, n) => [paperDepth(p - 1), paperDepth(n - p)]
  const small = edges(50, 60)
  const large = edges(50, 1000)
  assert.equal(small[0], large[0])
  assert.equal(small[1], paperDepth(10))
  assert.equal(large[1], paperDepth(950))
  assert.ok(large[1] > small[1])
  assert.equal(paperDepth(0), 0)
  assert.ok(paperDepth(100000) < 20)
  assert.ok(paperDepth(1000) - paperDepth(900) < paperDepth(100))
})

test('收书跨路由连续对准实际封面，宽窄屏均不换书脊', () => {
  for (const [source, cover] of [
    [{ left: 40, top: 140, width: 1200, height: 635 }, { left: 346, top: 174, width: 589, height: 560 }],
    [{ left: -284, top: 147, width: 592, height: 620 }, { left: 12, top: 150, width: 296, height: 355 }],
  ]) {
    assert.deepEqual(sealPlacement(source, cover, 0), {
      left: source.left + source.width / 2, top: source.top, scaleX: 1, scaleY: 1, angle: 0,
    })
    const closed = sealPlacement(source, cover, 1)
    assert.equal(closed.left, cover.left)
    assert.equal(closed.top, cover.top)
    assert.ok(Math.abs(closed.scaleX * source.width / 2 - cover.width) < .0001)
    assert.ok(Math.abs(closed.scaleY * source.height - cover.height) < .0001)
    assert.equal(closed.angle, 180)
    assert.ok(sealPlacement(source, cover, .5).angle > 80)
  }
})

test('进出长卷只翻一叠，时长不随记录页数变化', () => {
  for (const passage of ['journey', 'discovery']) {
    const first = turnPlan(1, passage)
    const last = turnPlan(-1390, passage)
    assert.equal(last.duration, first.duration)
    assert.equal(last.forward, false)
    assert.ok(first.duration > 0 && first.duration < 750)
    assert.equal(turnPlan(0, passage).duration, 0)
  }
})
