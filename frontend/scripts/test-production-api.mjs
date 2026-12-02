import assert from 'node:assert/strict'
import { mkdtemp, rm } from 'node:fs/promises'
import { join } from 'node:path'
import test from 'node:test'
import { fileURLToPath, pathToFileURL } from 'node:url'
import { build } from 'vite'

test('生产构建即使带有 Mock 开关也使用真实媒体和导出协议', async t => {
  process.env.VITE_USE_MOCK = 'true'
  process.env.VITE_API_BASE = ''
  const src = fileURLToPath(new URL('../src/', import.meta.url))
  const outDir = await mkdtemp(fileURLToPath(new URL('../node_modules/.api-test-', import.meta.url)))
  t.after(() => rm(outDir, { recursive: true, force: true }))
  await build({
    configFile: false,
    logLevel: 'error',
    resolve: { alias: { '@': src } },
    build: {
      outDir,
      lib: {
        entry: {
          http: join(src, 'shared/api/http.ts'),
          media: join(src, 'modules/media/api/media.api.ts'),
          images: join(src, 'shared/utils/media.ts'),
          exports: join(src, 'modules/data-management/api/data.api.ts'),
        },
        formats: ['es'],
        fileName: (_, name) => name + '.mjs',
      },
      rollupOptions: { external: ['axios', 'element-plus'] },
    },
  })
  const load = name => import(pathToFileURL(join(outDir, name + '.mjs')).href)
  const { default: http } = await load('http')
  const { mediaApi } = await load('media')
  const { mediaThumbnailUrl, trialIllustrationUrl } = await load('images')
  const { dataApi, accountArchiveAvailable } = await load('exports')
  assert.equal(http.defaults.baseURL, '/api/v1')
  assert.equal(mediaApi.url('42'), '/api/v1/media/42/content')
  assert.equal(mediaThumbnailUrl('42'), '/api/v1/media/42/thumbnail?size=small')
  assert.equal(trialIllustrationUrl('2025-01-01'), '/api/v1/trial/illustrations/2025-01-01')
  assert.equal(accountArchiveAvailable, true)

  // 在 Axios 发出请求时核对最终负载。下载由浏览器处理，这里只验证生成的文件信息。
  globalThis.document = {
    cookie: 'XSRF-TOKEN=example',
    createElement: () => ({ click() {}, remove() {} }),
    body: { appendChild() {}, removeChild() {} },
  }
  t.after(() => { delete globalThis.document })
  const requests = []
  const blob = new Blob(['# 日记'])
  http.defaults.adapter = async config => {
    requests.push(config)
    return { config, data: config.url === '/exports' ? blob : { code: 0, data: {} }, status: 200, headers: {} }
  }
  const photo = new File(['photo'], 'photo.png', { type: 'image/png' })
  await mediaApi.upload(photo)
  const file = await dataApi.exportFile({ format: 'markdown', include: ['diaries'] })
  assert.deepEqual(requests.map(request => request.url), ['/media', '/exports'])
  assert.equal(requests[0].headers.get('X-XSRF-TOKEN'), 'example')
  assert.ok(requests[0].data instanceof FormData)
  assert.equal(requests[0].data.get('file'), photo)
  assert.equal(requests[1].responseType, 'blob')
  assert.deepEqual(file, { fileName: 'myLife-export.md', sizeBytes: blob.size })
})
