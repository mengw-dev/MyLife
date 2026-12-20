import assert from 'node:assert/strict'
import { readFile } from 'node:fs/promises'
import test from 'node:test'
import ts from 'typescript'

const source = await readFile(new URL('../src/modules/library/catalog.ts', import.meta.url), 'utf8')
const { outputText } = ts.transpileModule(source, {
  compilerOptions: { target: ts.ScriptTarget.ES2022, module: ts.ModuleKind.ES2022 },
})
const { isCatalogView, groupCatalog, bookPage, searchAll, defaultCatalog, catalogPreference } =
  await import('data:text/javascript;base64,' + Buffer.from(outputText).toString('base64'))

test('同一日共用日号，保持本页的年月顺序和同日各篇的顺序', () => {
  const rows = ['2027-01-01', '2026-12-22', '2026-12-22', '2026-12-22', '2026-12-20', '2026-11-30']
    .map((date, index) => ({ date, id: String(index) }))
  const years = groupCatalog(rows)
  assert.deepEqual([...years.keys()], ['2027', '2026'])
  assert.deepEqual([...years.get('2026').keys()], ['2026-12', '2026-11'])
  const days = years.get('2026').get('2026-12')
  assert.equal(days.size, 2)
  assert.deepEqual(days.get('2026-12-22'), rows.slice(1, 4))
  assert.equal(groupCatalog([]).size, 0)
})

test('书页定位使用字符串主键，切到全站搜索不泄漏局部类型与分页', () => {
  const back = '/manage/library?q=毕业&types=study&page=8'
  const target = { type: 'study', id: '9007199254740993' }
  for (const catalog of [false, true]) {
    const day = bookPage(target, '2026-12-22', back, catalog)
    assert.deepEqual(day.params, { date: '2026-12-22' })
    assert.deepEqual(day.query, { focusType: 'study', focusId: target.id, source: catalog ? 'catalog' : 'library', back })
  }
  assert.deepEqual(searchAll('毕业', back).query, { q: '毕业' })
  assert.deepEqual(searchAll('', back).query, {})
  assert.equal(searchAll('', back).state.libraryOrigin, back)
})

test('新旧账号与体验会话独立记住视图，无持久化时仍保留默认值', () => {
  const old = { id: '1', createdAt: '2026-12-16T15:59:59Z' }
  const recent = { id: '2', createdAt: '2026-12-16T16:00:00Z' }
  const trial = { ...old, trial: true }
  assert.equal(defaultCatalog(null), false)
  assert.equal(defaultCatalog(old), false)
  assert.equal(defaultCatalog(recent), true)
  assert.equal(defaultCatalog(trial), true)
  const storage = () => {
    const saved = new Map()
    return { setItem: (k, v) => saved.set(k, v), getItem: k => saved.get(k) }
  }
  for (const key of ['localStorage', 'sessionStorage']) {
    Object.defineProperty(globalThis, key, { value: storage(), configurable: true })
  }
  catalogPreference(old, true)
  catalogPreference(trial, false)
  assert.equal(catalogPreference(old), true)
  assert.equal(catalogPreference(recent), true)
  assert.equal(catalogPreference(trial), false)
  Object.defineProperty(globalThis, 'localStorage', { get() { throw Error() } })
  assert.equal(catalogPreference(old), false)
})

test('书页布局与目录内容使用同一个模式判断，旧单条链接优先简洁模式', () => {
  assert.equal(isCatalogView({}, true), true)
  assert.equal(isCatalogView({ item: 'diary-2' }, true), false)
  assert.equal(isCatalogView({ view: 'catalog', item: 'diary-2' }, false), true)
  assert.equal(isCatalogView({ view: 'split' }, true), false)
})
