import assert from 'node:assert/strict'
import { after, before, test } from 'node:test'
import { effectScope, nextTick, ref } from 'vue'
import { createServer } from 'vite'

let server, useBookArrival, reducedMotion
const previousDocument = globalThis.document
const previousMatchMedia = globalThis.matchMedia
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
  const motion = await server.ssrLoadModule('/src/shared/composables/useMotionPreference.ts')
  reducedMotion = motion.reducedMotion
  const book = await server.ssrLoadModule('/src/modules/timeline/composables/useBookArrival.ts')
  useBookArrival = book.useBookArrival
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
    if (previous === undefined) delete globalThis.document
    else globalThis.document = previous
  })
  const cover = ref(true)
  const arrival = scope.run(() => useBookArrival(cover))
  return { cover, arrival, doc, scope }
}

test('开卷先印纸面，翻页完毕后落笔，触纸后才开始显影', async t => {
  const { cover, arrival } = opening(t)
  const phase = () => arrival.phase.value
  assert.equal(phase(), 'covered')
  arrival.print()
  assert.equal(phase(), 'printed')
  arrival.contact()
  assert.equal(phase(), 'printed')
  assert.equal(cover.value, true)
  arrival.finishTurn()
  await nextTick()
  assert.equal(cover.value, false)
  assert.equal(phase(), 'landing')
  arrival.contact()
  assert.equal(phase(), 'awakening')
  arrival.reset()
  assert.equal(phase(), 'live')
  cover.value = true
  await nextTick()
  assert.equal(phase(), 'covered')
})

test('提前接管后，过期的翻页完成和落笔事件不能再次唤醒动画', t => {
  const { cover, arrival } = opening(t)
  arrival.print()
  arrival.skip()
  arrival.finishTurn()
  arrival.contact()
  assert.equal(cover.value, false)
  assert.equal(arrival.phase.value, 'live')
})

test('后台中止翻页，离开页面后不再接收旧文档事件', async t => {
  const { cover, arrival, doc, scope } = opening(t)
  arrival.print()
  doc.hidden = true
  doc.dispatchEvent(new Event('visibilitychange'))
  assert.equal(cover.value, false)
  assert.equal(arrival.phase.value, 'live')
  cover.value = true
  await nextTick()
  arrival.print()
  scope.stop()
  doc.dispatchEvent(new Event('visibilitychange'))
  assert.equal(cover.value, true)
})

test('翻页途中启用减少动效，立即返回可交互时间线', async t => {
  const { cover, arrival } = opening(t)
  t.after(() => { reducedMotion.value = false })
  arrival.print()
  reducedMotion.value = true
  await nextTick()
  assert.equal(cover.value, false)
  assert.equal(arrival.phase.value, 'live')
})

test('落笔前仅准备纸面，跳帧补算与逐帧计算得到相同的水彩遮罩', async () => {
  const { paintWash } = await server.ssrLoadModule('/src/modules/timeline/components/opening/watercolor.ts')
  const { landingMs, washMs } = await server.ssrLoadModule('/src/modules/yearbook/components/opening/penMotion.ts')
  const sheet = { width: 40, height: 30 }

  function render(preroll) {
    let pixels, samples = 0
    const context = {
      createImageData: (w, h) => ({ data: new Uint8ClampedArray(w * h * 4) }),
      putImageData: image => { pixels = image.data.slice() },
    }
    const paint = paintWash({ getContext: () => context }, sheet, (_, y) => {
      samples++
      return y * washMs
    }, () => assert.fail('收笔后的水彩不应再描金线'))
    if (preroll) {
      paint(-landingMs / 2)
      assert.ok(samples > 0 && samples < sheet.width * sheet.height)
      assert.equal(pixels, undefined)
    }
    paint(washMs - 185)
    assert.equal(samples, sheet.width * sheet.height)
    assert.equal(pixels[3], 0)
    assert.equal(pixels.at(-1), 255)
    return pixels
  }

  assert.deepEqual(render(true), render(false))
})
