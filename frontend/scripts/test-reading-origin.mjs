import assert from 'node:assert/strict'
import { readFile } from 'node:fs/promises'
import test from 'node:test'
import ts from 'typescript'

const source = await readFile(new URL('../src/shared/utils/listOrigin.ts', import.meta.url), 'utf8')
const { outputText } = ts.transpileModule(source, {
  compilerOptions: { target: ts.ScriptTarget.ES2022, module: ts.ModuleKind.ES2022 },
})
const { listOrigin } = await import('data:text/javascript;base64,' + Buffer.from(outputText).toString('base64'))

test('阅读返回恢复笔记关键词、分页、分类和原目录，不回放编辑指令', () => {
  const path = '/manage/knowledge/notes'
  const filters = { keyword: '答辩 A+B & Java', categoryId: '31', page: '3', pageSize: '20', fromCatalog: '/manage/library?item=diary-12' }
  const from = path + '?' + new URLSearchParams({ ...filters, edit: '9', createDate: '2026-03-01', draft: 'd', back: '/other' })
  assert.deepEqual(listOrigin(from, path), { path, query: filters })
})

test('单篇仅允许返回来源列表本身，拒绝外站、其他路径、假前缀及多值', () => {
  const path = '/manage/events'
  for (const source of ['//example.org', 'https://example.org', path + '/new', path + '2', '/manage/diaries', [path], null]) {
    assert.equal(listOrigin(source, path), undefined)
  }
  assert.deepEqual(listOrigin(path, path), { path, query: {} })
})

test('当天阅读带回类型分页与时间线视角', () => {
  const path = '/timeline/day/2026-06-24'
  const query = { types: 'diary,event', diaryPage: '2', stageId: '9', scale: '65', offset: '2.75', center: '2026-06-24' }
  assert.deepEqual(listOrigin(path + '?' + new URLSearchParams(query), path), { path, query })
})
