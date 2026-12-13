// 不对模板、字符串或用户文件做全局重排；只检查收录的前端源码。
import { readdir, readFile, writeFile } from 'node:fs/promises'
import { join } from 'node:path'
import { fileURLToPath } from 'node:url'
import { parse } from 'vue/compiler-sfc'

const root = fileURLToPath(new URL('../', import.meta.url))
const write = process.argv.includes('--write')
let errors = 0

async function check(path) {
  const source = await readFile(join(root, path), 'utf8')
  if (path.endsWith('.vue')) {
    const result = parse(source, { filename: path })
    for (const error of result.errors) {
      console.error(path, String(error))
      errors++
    }
  }
  const normalized = source.replace(/[ \t]+(?=\r?$)/gm, '')
  if (source !== normalized) {
    if (write) await writeFile(join(root, path), normalized)
    else {
      console.error(path, '行末含空白字符')
      errors++
    }
  }
}

async function walk(dir) {
  for (const entry of await readdir(join(root, dir), { withFileTypes: true })) {
    const path = join(dir, entry.name)
    if (entry.isDirectory()) await walk(path)
    else if (entry.isFile() && /\.(ts|vue|css|mjs)$/.test(entry.name)) await check(path)
  }
}

await walk('src')
await walk('scripts')
await check('vite.config.ts')
if (errors) process.exitCode = 1
