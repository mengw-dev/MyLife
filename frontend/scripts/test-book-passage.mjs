import assert from 'node:assert/strict'
import { after, before, test } from 'node:test'
import { createServer } from 'vite'

let server, turnPlan, activeSheets, paperDepth
before(async () => {
  server = await createServer({
    server: { middlewareMode: true, ws: false, watch: null },
    appType: 'custom',
    optimizeDeps: { noDiscovery: true, include: [] },
  })
  ;({ turnPlan, activeSheets, paperDepth } = await server.ssrLoadModule('/src/modules/yearbook/turnGeometry.ts'))
})
after(() => server.close())

test('以实际跨页差反向翻页，首尾逐张，中段仅计算可见纸扇', () => {
  const samples = [[1, 1], [7, 7], [15, 15], [30, 22], [100, 35], [500, 55], [1000, 70], [3000, 90]]
  for (const [distance, count] of samples) {
    const plan = turnPlan(distance)
    assert.equal(plan.count, count)
    assert.ok(plan.duration >= 700 && plan.duration <= 4200)
    assert.deepEqual(turnPlan(-distance), { ...plan, forward: false })
    const seen = new Set()
    for (let ms = 0; ms < plan.duration; ms += 16) {
      const active = activeSheets(ms / plan.duration, count)
      assert.ok(active.length <= 9)
      for (const leaf of active) {
        assert.ok(leaf.phase >= 0 && leaf.phase <= 1)
        seen.add(leaf.index)
      }
    }
    assert.equal(seen.size, count)
    assert.deepEqual(activeSheets(1, count), [])
  }
  assert.equal(turnPlan(0).duration, 0)
  assert.equal(turnPlan(90000).duration, 4200)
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
