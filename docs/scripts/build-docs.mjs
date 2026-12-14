import fs from 'node:fs';
import path from 'node:path';
import { fileURLToPath } from 'node:url';
import { marked } from 'marked';

export const docsDir = path.resolve(path.dirname(fileURLToPath(import.meta.url)), '..');
export const outDir = path.join(docsDir, 'mylife-docs');
export const pages = [
  ['00-文档导航与决策基线.md','00-guide.html','阅读指南'],
  ['01-产品需求说明书.md','01-prd.html','产品需求'],
  ['02-API接口文档.md','02-api.html','API 契约'],
  ['03-数据库设计文档.md','03-database.html','数据库'],
  ['04-项目开发规范.md','04-standards.html','开发规范'],
  ['05-产品与时间线设计评审.md','05-review.html','历史评审'],
  ['06-前端体验与视觉设计规范.md','06-ui-design.html','UI 与主题'],
  ['07-核心业务实现方案与技术亮点.md','07-implementation.html','实现方案'],
  ['08-功能路线图与讨论决策记录.md','08-roadmap.html','分期与决策'],
  ['09-AI代码改造执行任务书.md','09-ai-execution.html','首版任务书'],
  ['10-首版验收场景与交付清单.md','10-acceptance.html','验收清单'],
  ['implementation/首版改造交付记录.md','11-delivery.html','交付记录'],
  ['12-曲折时间长廊设计与实现约定.md','12-journey.html','曲折时间长廊'],
  ['implementation/曲折长廊改造交付记录.md','13-journey-delivery.html','长廊交付记录'],
  ['14-沉浸式连续时间线与心路编辑实现方案.md','14-immersive-journey.html','连续缩放与心路'],
  ['15-人生岔路小游戏未来扩展方案.md','15-life-forks.html','未来：人生岔路'],
  ['implementation/沉浸时间线与心路交付记录.md','16-immersive-delivery.html','S1 交付记录'],
  ['17-私人年鉴与记录库体验设计及实测.md','17-almanac-library.html','年鉴与记录库设计'],
  ['implementation/时间线日汇总表.md','18-timeline-daily-summary.html','时间线日汇总'],
];
const escapeHtml = s => s.replaceAll('&','&amp;').replaceAll('<','&lt;').replaceAll('>','&gt;').replaceAll('"','&quot;');
export const toHeadingId = s => s.toLowerCase().replace(/[^\p{L}\p{N}\s-]/gu,'').trim().replace(/\s+/g,'-');
export function removeMarkdownToc(md) { return md.replace(/^## 目录\s*\n[\s\S]*?(?=^## |$(?![\s\S]))/m,''); }
function collectHeadings(md) {
  const counts = new Map();
  return marked.lexer(removeMarkdownToc(md)).filter(t=>t.type==='heading').map(t=>{
    const base=toHeadingId(t.text), n=counts.get(base)||0; counts.set(base,n+1);
    return {...t,id:base+(n?`-${n}`:'')};
  });
}
export function replaceMarkdownToc(md) {
  const body=removeMarkdownToc(md);
  const list=collectHeadings(body).filter(h=>h.depth===2).map(h=>`- [${h.text}](#${h.id})`).join('\n');
  const i=body.search(/^## /m);
  return i<0?body:body.slice(0,i)+`## 目录\n\n${list}\n\n`+body.slice(i);
}
export function renderMarkdownBody(md) {
  const body=removeMarkdownToc(md);
  const hs=collectHeadings(body); let cursor=0;
  const renderer=new marked.Renderer();
  renderer.heading=function(token){const h=hs[cursor++];return `<h${token.depth} id="${escapeHtml(h.id)}">${this.parser.parseInline(token.tokens)}</h${token.depth}>\n`;};
  let html=marked.parse(body,{renderer});
  html=html.replace(/href="([^"]+)"/g,(all,url)=>{
    const [file,...hash]=url.split('#'); let decoded;
    try{decoded=decodeURIComponent(file);}catch{return all;}
    const mapped=pages.find(p=>p[0]===decoded || p[0]==='implementation/'+decoded)?.[1] || (decoded==='mylife-docs/index.html'?'index.html':null);
    return mapped?`href="${mapped}${hash.length?'#'+hash.join('#'):''}"`:all;
  });
  return html.replaceAll('src="mylife-docs/assets/design/', 'src="assets/design/')
    .replaceAll('<table>','<div class="table-wrap"><table>').replaceAll('</table>','</table></div>');
}
function renderPageLayout(title,active,body,hs=[]) {
  const nav=pages.map(p=>`<a href="${p[1]}"${active===p[1]?' class="active" aria-current="page"':''}>${p[2]}</a>`).join('\n');
  const toc=hs.filter(h=>h.depth===2||h.depth===3).map(h=>`<a class="toc-link toc-h${h.depth}" href="#${escapeHtml(h.id)}">${escapeHtml(h.text)}</a>`).join('\n');
  return `<!DOCTYPE html>
<html lang="zh-CN"><head><meta charset="UTF-8"><meta name="viewport" content="width=device-width, initial-scale=1"><title>MyLife · ${escapeHtml(title)}</title><link rel="stylesheet" href="assets/site.css"></head>
<body><header class="topbar"><div class="topbar-inner"><a class="brand" href="index.html">MyLife <span class="brand-sub">项目文档</span></a><button class="nav-toggle" aria-label="展开文档导航" aria-controls="doc-navigation" aria-expanded="false" type="button">目录</button><nav class="topnav" id="doc-navigation" aria-label="文档导航"><a href="index.html"${active==='index.html'?' class="active" aria-current="page"':''}>首页</a>${nav}</nav></div></header>
<details class="toc-mobile"><summary>本页目录</summary><nav class="toc-body" id="toc-mobile" aria-label="本页目录">${toc}</nav></details>
<div class="layout"><aside class="toc"><p class="toc-title">本页目录</p><nav id="toc-desktop" aria-label="本页目录">${toc}</nav></aside><main class="content"><!-- content:start -->${body}<!-- content:end --></main></div>
<footer class="site-footer"><a href="17-almanac-library.html">年鉴与记录库设计背景</a> · <a href="00-guide.html">当前范围与阅读说明</a></footer><script src="assets/site.js"></script></body></html>\n`;
}
export function renderDocument(label, htmlFile, markdown) {
  return renderPageLayout(label, htmlFile, renderMarkdownBody(markdown), collectHeadings(markdown));
}
export function renderHomePage() {
  const guide = fs.readFileSync(path.join(docsDir, pages[0][0]), 'utf8');
  const summary = guide.match(/^### 现在可以做什么\s*\n([\s\S]*?)(?=^###? )/m);
  if (!summary) throw new Error('阅读指南缺少“现在可以做什么”小节');
  const body=`<div class="doc-head"><p class="doc-kicker">MYLIFE · WEB 版阅读指南</p><h1>把人生留住，慢慢翻阅。</h1><p class="lede">从一天的记录出发，了解它怎样写入、查找、回顾和导出。</p></div>
<h2 id="scope">现在可以做什么</h2>${renderMarkdownBody(summary[1].trim())}
<h2 id="reading">从这里开始阅读</h2><p><a href="00-guide.html#从页面追到数据">从页面追到数据</a>，再对照<a href="02-api.html">接口</a>、<a href="03-database.html">数据库</a>和<a href="10-acceptance.html#10-当前-web-版验收总表">现版验收总表</a>。</p><div class="table-wrap"><table><thead><tr><th>文档</th><th>主要用途</th></tr></thead><tbody>${pages.map(p=>`<tr><td><a href="${p[1]}">${escapeHtml(path.basename(p[0],'.md'))}</a></td><td>${p[2]}</td></tr>`).join('')}</tbody></table></div>
<h2 id="status">如何理解文档状态</h2><p>路线图和首版任务书记录当时的设计取舍，交付记录只证明对应版本的验证结果。<a href="prototypes/curved-journey.html">旧交互预览</a>是历史原型。年度心路编辑与<a href="15-life-forks.html">人生岔路小游戏</a>不属于已交付功能。</p>`;
  return renderPageLayout('文档首页','index.html',body,[
    {depth:2,id:'scope',text:'现在可以做什么'},
    {depth:2,id:'reading',text:'从这里开始阅读'},
    {depth:2,id:'status',text:'文档状态'},
  ]);
}
export function buildDocumentation() {
  fs.mkdirSync(outDir,{recursive:true});
  fs.mkdirSync(path.join(outDir,'prototypes'),{recursive:true});
  fs.copyFileSync(path.join(docsDir,'prototypes/curved-journey.html'),path.join(outDir,'prototypes/curved-journey.html'));
  for(const [mdFile,htmlFile,label] of pages){
    const source=path.join(docsDir,mdFile),previous=fs.readFileSync(source,'utf8');
    const md=replaceMarkdownToc(previous);
    if (md.replaceAll('\r\n', '\n') !== previous.replaceAll('\r\n', '\n')) {
      fs.writeFileSync(source, md);
    }
    fs.writeFileSync(path.join(outDir, htmlFile), renderDocument(label, htmlFile, md));
  }
  fs.writeFileSync(path.join(outDir,'index.html'),renderHomePage());
  console.log(`Generated ${pages.length} documents and index from Markdown.`);
}
if(process.argv[1]&&path.resolve(process.argv[1])===fileURLToPath(import.meta.url))buildDocumentation();
