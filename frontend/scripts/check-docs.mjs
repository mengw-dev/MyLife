import assert from 'node:assert/strict'
import { execFileSync } from 'node:child_process'
import { readFileSync } from 'node:fs'
import { posix as path } from 'node:path'
import { fileURLToPath } from 'node:url'
import { marked } from 'marked'

// 只认 Git 中的路径，避免本机的草稿或生成文件替新克隆掩盖断链。
const root = fileURLToPath(new URL('../../', import.meta.url))
const files = execFileSync('git', ['ls-files', '-z'], { cwd: root, encoding: 'utf8' })
  .split('\0').filter(Boolean)
const paths = new Set(files)
for (const file of files) {
  for (let dir = path.dirname(file); dir !== '.'; dir = path.dirname(dir)) paths.add(dir)
}

const headings = new Map()
const links = []
let examples = 0
for (const file of files.filter(name => name.endsWith('.md'))) {
  const markdown = readFileSync(path.join(root, file), 'utf8')
  const ids = new Set()
  headings.set(file, ids)
  const tokens = marked.lexer(markdown)
  marked.walkTokens(tokens, token => {
    if (token.type === 'link' || token.type === 'image') {
      links.push({ file, url: token.href })
    } else if (token.type === 'heading') {
      const base = token.text.toLowerCase().replace(/[^\p{L}\p{N}_ -]/gu, '').replaceAll(' ', '-')
      let id = base
      for (let suffix = 1; ids.has(id); suffix++) id = base + '-' + suffix
      ids.add(id)
    } else if (token.type === 'code') {
      if (/^`{3}/.test(token.raw)) {
        assert(/\n`{3,}\s*$/.test(token.raw), file + ': 未闭合的代码块')
      }
      if (token.lang === 'json') {
        try {
          JSON.parse(token.text)
        } catch (error) {
          throw new Error(file + ': JSON 示例无效', { cause: error })
        }
        examples++
      }
    }
  })
}

let localLinks = 0
for (const { file, url } of links) {
  if (/^(https?:|mailto:|data:)/i.test(url)) continue
  const [relative, fragment] = url.split('#')
  const target = relative ? path.join(path.dirname(file), decodeURIComponent(relative)) : file
  assert(paths.has(target), file + ': 仓库缺少 ' + url)
  if (fragment && headings.has(target)) {
    assert(headings.get(target).has(decodeURIComponent(fragment)), file + ': 锚点不存在 ' + url)
  }
  localLinks++
}

console.log('文档检查通过：%d 个 Markdown 文件，%d 个内部链接和图片，%d 段 JSON 示例。',
  headings.size, localLinks, examples)
