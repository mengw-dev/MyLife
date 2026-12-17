import assert from 'node:assert/strict'
import { readFile } from 'node:fs/promises'
import test from 'node:test'
import ts from 'typescript'

const source = await readFile(new URL('../src/modules/timeline/utils/reviewPeriod.ts', import.meta.url), 'utf8')
const { outputText } = ts.transpileModule(source, {
  compilerOptions: { target: ts.ScriptTarget.ES2022, module: ts.ModuleKind.ES2022 },
})
const { periodRecordSearch } = await import('data:text/javascript;base64,' + Buffer.from(outputText).toString('base64'))

test('回顾保留完整自然年，不借用正文的页码或原记录库条件', () => {
  assert.deepEqual(periodRecordSearch(9999), { name: 'search', query: { from: '9999-01-01', to: '9999-12-31' } })
})
test('月度范围包含最后一天，保留闰日但不伪造平年闰日', () => {
  assert.deepEqual(periodRecordSearch(2024, 2).query, { from: '2024-02-01', to: '2024-02-29' })
  assert.equal(periodRecordSearch(1900, 2).query.to, '1900-02-28')
  assert.equal(periodRecordSearch(2026, 6).query.to, '2026-06-30')
})
