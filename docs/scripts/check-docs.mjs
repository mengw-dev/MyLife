import fs from 'node:fs';
import path from 'node:path';
import assert from 'node:assert/strict';
import { docsDir,outDir,pages,renderMarkdownBody } from './build-docs.mjs';

let links=0;
assert.equal(fs.readFileSync(path.join(docsDir,'prototypes/curved-journey.html'),'utf8'),fs.readFileSync(path.join(outDir,'prototypes/curved-journey.html'),'utf8'),'stale curved journey prototype');
const files=[...pages.map(p=>p[1]),'index.html'];
const contents=new Map(files.map(n=>[n,fs.readFileSync(path.join(outDir,n),'utf8')]));
for(const [mdFile,htmlFile] of pages){
  const md=fs.readFileSync(path.join(docsDir,mdFile),'utf8');
  assert.equal((md.match(/^```/gm)||[]).length%2,0,`${mdFile}: code fences`);
  const html=contents.get(htmlFile), rendered=html.match(/<!-- content:start -->([\s\S]*?)<!-- content:end -->/)[1];
  assert.equal(rendered,renderMarkdownBody(md),`${htmlFile}: stale content`);
  for(const block of md.matchAll(/```json\s*\n([\s\S]*?)\n```/g))JSON.parse(block[1]);
}
for(const [name,html] of contents){
  assert.equal((html.match(/<main\b/g)||[]).length,1,`${name}: main`);
  const ids=[...html.matchAll(/\bid="([^"]+)"/g)].map(m=>m[1]);
  assert.equal(new Set(ids).size,ids.length,`${name}: duplicate IDs`);
  for(const m of html.matchAll(/(?:href|src)="([^"]+)"/g)){
    const url=m[1];if(/^(https?:|mailto:|data:)/.test(url))continue;
    const [file,fragment]=url.split('#');
    const target=path.resolve(outDir,decodeURIComponent(file||name));
    assert(fs.existsSync(target),`${name}: missing ${url}`);
    if(fragment){const targetHtml=fs.readFileSync(target,'utf8');assert(targetHtml.includes(`id="${decodeURIComponent(fragment)}"`),`${name}: missing anchor ${url}`);}
    links++;
  }
  for(const [,href] of pages)assert(html.includes(`href="${href}"`),`${name}: missing navigation ${href}`);
}
const cssPath=path.join(outDir,'assets/site.css');
for(const m of fs.readFileSync(cssPath,'utf8').matchAll(/url\(['"]?([^)'"\s]+)['"]?\)/g)){
  if(!/^(https?:|data:)/.test(m[1]))assert(fs.existsSync(path.resolve(path.dirname(cssPath),m[1])),`missing CSS resource ${m[1]}`);
}
console.log(`Passed: ${pages.length} Markdown/HTML pairs, JSON examples, ${files.length} pages, ${links} links/anchors and CSS resources.`);
