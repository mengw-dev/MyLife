import assert from 'node:assert/strict'
import { after, before, test } from 'node:test'
import { ID_INJECTION_KEY, ZINDEX_INJECTION_KEY } from 'element-plus'
import { createPinia } from 'pinia'
import { createSSRApp } from 'vue'
import { renderToString } from 'vue/server-renderer'
import { createMemoryHistory, createRouter } from 'vue-router'
import { createServer } from 'vite'

let server
before(async () => {
  process.env.VITE_USE_MOCK = 'true'
  server = await createServer({
    configFile: 'vite.config.ts',
    server: { middlewareMode: true, ws: false, watch: null },
    appType: 'custom',
    optimizeDeps: { noDiscovery: true, include: [] },
  })
})
after(async () => { await server?.close() })

test('Mock 同一张照片使用稳定的本地插图，不传出照片标识', async () => {
  const { mediaUrl, mediaThumbnailUrl } = await server.ssrLoadModule('/src/shared/utils/media.ts')
  for (const id of ['701', '702', '703']) {
    const url = mediaUrl(id)
    assert.match(url, /^\/src\/assets\/scenes\/lake-(day\.jpg|night\.jpg|mist\.webp)$/)
    assert.equal(mediaThumbnailUrl(id), url)
  }
})

test('搜索页面按照片类型和日期、阶段条件请求统一查询', async () => {
  const { default: SearchView } = await server.ssrLoadModule('/src/modules/search/views/SearchView.vue')
  const { default: http } = await server.ssrLoadModule('/src/shared/api/http.ts')
  const requests = []
  http.defaults.adapter = async config => {
    requests.push(config)
    return { config, status: 200, headers: {}, data: { code: 0, data: { records: [], pages: 1, total: 0 } } }
  }
  const router = createRouter({
    history: createMemoryHistory(),
    routes: [{ path: '/search', name: 'search', component: SearchView }],
  })
  const query = { q: '河', types: 'media', from: '2026-03-01', to: '2026-03-09', stageId: '72' }
  await router.push({ name: 'search', query })
  const app = createSSRApp(SearchView).use(createPinia()).use(router)
  app.provide(ID_INJECTION_KEY, { prefix: 1, current: 0 })
  app.provide(ZINDEX_INJECTION_KEY, { current: 0 })
  await renderToString(app)
  await new Promise(resolve => setImmediate(resolve))
  const result = requests.filter(config => config.url === '/search')
  assert.equal(result.length, 1)
  assert.deepEqual(result[0].params, { ...query, page: 1, pageSize: 10 })
  assert.ok(!requests.some(config => config.url === '/media'))
})
