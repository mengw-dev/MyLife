import assert from 'node:assert/strict'
import { readFile } from 'node:fs/promises'
import test from 'node:test'
import ts from 'typescript'

const src = await readFile(new URL('../src/shared/utils/date.ts', import.meta.url), 'utf8')
const { outputText } = ts.transpileModule(src, {
  compilerOptions: { target: ts.ScriptTarget.ES2022, module: ts.ModuleKind.ES2022 },
})
const dates = await import('data:text/javascript;base64,' + Buffer.from(outputText).toString('base64'))

test('年鉴今天和时刻展示固定按上海换日，记录日期不平移', () => {
  const previous = process.env.TZ
  try {
    for (const zone of ['America/Los_Angeles', 'Asia/Shanghai', 'Pacific/Auckland']) {
      process.env.TZ = zone
      assert.equal(dates.todayKey(new Date('2026-12-31T15:59:59Z')), '2026-12-31')
      assert.equal(dates.todayKey(new Date('2026-12-31T16:00:00Z')), '2027-01-01')
      assert.equal(dates.timestampDate('2026-12-31T16:00:00'), '2027-01-01')
      assert.equal(dates.displayTimestamp('2026-12-31T16:00:00Z', true), '2027-01-01 00:00')
      assert.equal(dates.displayTimestamp('2027-01-01T00:15:00+08:00'), dates.displayTimestamp('2026-12-31T16:15:00Z'))
      assert.equal(dates.toDateKey(dates.parseDateKey('2024-02-29')), '2024-02-29')
    }
  } finally {
    if (previous === undefined) delete process.env.TZ
    else process.env.TZ = previous
  }
})
