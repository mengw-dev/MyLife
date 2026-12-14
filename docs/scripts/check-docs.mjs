import fs from 'node:fs';
import path from 'node:path';
import assert from 'node:assert/strict';
import { docsDir, outDir, pages, renderHomePage, renderDocument, replaceMarkdownToc } from './build-docs.mjs';

const normalizeLines = value => value.replace(/\r\n/g, '\n');
const prototypePath = 'prototypes/curved-journey.html';
assert.equal(
  fs.readFileSync(path.join(docsDir, prototypePath), 'utf8'),
  fs.readFileSync(path.join(outDir, prototypePath), 'utf8'),
  'stale curved journey prototype',
);

const htmlFiles = [...pages.map(([, htmlFile]) => htmlFile), 'index.html'];
const htmlByFile = new Map(
  htmlFiles.map(file => [file, fs.readFileSync(path.join(outDir, file), 'utf8')]),
);

const stale = [];
for (const [markdownFile, htmlFile, label] of pages) {
  const markdown = fs.readFileSync(path.join(docsDir, markdownFile), 'utf8');
  assert.equal((markdown.match(/^```/gm) || []).length % 2, 0, `${markdownFile}: code fences`);
  if (normalizeLines(markdown) !== normalizeLines(replaceMarkdownToc(markdown))) {
    stale.push(markdownFile);
  }
  if (normalizeLines(htmlByFile.get(htmlFile)) !== normalizeLines(renderDocument(label, htmlFile, markdown))) {
    stale.push(htmlFile);
  }

  for (const [, example] of markdown.matchAll(/```json\s*\n([\s\S]*?)\n```/g)) {
    JSON.parse(example);
  }
}

if (normalizeLines(htmlByFile.get('index.html')) !== normalizeLines(renderHomePage())) {
  stale.push('index.html');
}
assert.equal(stale.length, 0, `文档未同步：${stale.join('、')}。请运行 node docs/scripts/build-docs.mjs`);

let links = 0;
for (const [htmlFile, html] of htmlByFile) {
  assert.equal((html.match(/<main\b/g) || []).length, 1, `${htmlFile}: main`);
  const ids = [...html.matchAll(/\bid="([^"]+)"/g)].map(([, id]) => id);
  assert.equal(new Set(ids).size, ids.length, `${htmlFile}: duplicate IDs`);

  for (const [, url] of html.matchAll(/(?:href|src)="([^"]+)"/g)) {
    if (/^(https?:|mailto:|data:)/.test(url)) continue;
    const [file, fragment] = url.split('#');
    const target = path.resolve(outDir, decodeURIComponent(file || htmlFile));
    assert(fs.existsSync(target), `${htmlFile}: missing ${url}`);
    if (fragment) {
      const targetHtml = fs.readFileSync(target, 'utf8');
      assert(targetHtml.includes(`id="${decodeURIComponent(fragment)}"`), `${htmlFile}: missing anchor ${url}`);
    }
    links++;
  }

  for (const [, href] of pages) {
    assert(html.includes(`href="${href}"`), `${htmlFile}: missing navigation ${href}`);
  }
}

const cssPath = path.join(outDir, 'assets/site.css');
const css = fs.readFileSync(cssPath, 'utf8');
for (const [, url] of css.matchAll(/url\(['"]?([^)'"\s]+)['"]?\)/g)) {
  if (/^(https?:|data:)/.test(url)) continue;
  assert(fs.existsSync(path.resolve(path.dirname(cssPath), url)), `missing CSS resource ${url}`);
}

console.log(`Passed: ${pages.length} Markdown/HTML pairs, JSON examples, ${htmlFiles.length} pages, ${links} links/anchors and CSS resources.`);
