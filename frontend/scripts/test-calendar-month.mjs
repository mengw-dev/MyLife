import assert from 'node:assert/strict'
import { after, before, test } from 'node:test'
import { createSSRApp } from 'vue'
import { renderToString } from 'vue/server-renderer'
import { createServer } from 'vite'

let server, CalendarMonth
before(async () => {
  server = await createServer({
    configFile: 'vite.config.ts',
    server: { middlewareMode: true, ws: false, watch: null },
    appType: 'custom',
    optimizeDeps: { noDiscovery: true, include: [] },
  })
  CalendarMonth = (await server.ssrLoadModule('/src/shared/components/CalendarMonth.vue')).default
})
after(async () => { await server?.close() })

async function calendar(props) {
  const html = await renderToString(createSSRApp(CalendarMonth, props))
  const buttons = [...html.matchAll(/<button\b[^>]+>/g)].map(match => match[0])
  const day = date => buttons.find(tag => tag.includes('data-date="' + date + '"'))
  return { html, day, days: buttons.filter(tag => tag.includes('data-date=')) }
}

test('日期边界包含当天，禁用越界天数和月份，键盘可聚焦闰日', async () => {
  const date = '2028-02-29'
  const { html, day, days } = await calendar({ month: '2028-02', from: '', minDate: date, maxDate: date })
  assert.equal(days.length, 29)
  assert.equal(days.filter(tag => !tag.includes('disabled')).length, 1)
  assert.doesNotMatch(day(date), /disabled/)
  assert.match(day(date), /tabindex="0"/)
  assert.match(html, /aria-label="上个月"[^>]*disabled/)
  assert.match(html, /aria-label="下个月"[^>]*disabled/)
})

test('共用月历未传日期限制时仍允许整月选择，保留原范围高亮', async () => {
  const { html, day, days } = await calendar({ month: '2027-02', from: '2027-02-24', to: '2027-02-27' })
  assert.equal(days.length, 28)
  assert.equal(days.filter(tag => tag.includes('disabled')).length, 0)
  assert.match(day('2027-02-24'), /aria-pressed="true"/)
  assert.match(day('2027-02-25'), /between/)
  assert.match(day('2027-02-27'), /aria-pressed="true"/)
  assert.doesNotMatch(html, /aria-label="[上下]个月"[^>]*disabled/)
})
