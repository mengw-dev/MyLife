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
  ['09-AI代码改造执行任务书.md','09-ai-execution.html','AI 改造任务'],
  ['10-首版验收场景与交付清单.md','10-acceptance.html','首版验收'],
  ['implementation/首版改造交付记录.md','11-delivery.html','交付记录'],
  ['12-曲折时间长廊设计与实现约定.md','12-journey.html','曲折时间长廊'],
  ['implementation/曲折长廊改造交付记录.md','13-journey-delivery.html','长廊交付记录'],
  ['14-沉浸式连续时间线与心路编辑实现方案.md','14-immersive-journey.html','连续缩放与心路'],
  ['15-人生岔路小游戏未来扩展方案.md','15-life-forks.html','未来：人生岔路'],
  ['implementation/沉浸时间线与心路交付记录.md','16-immersive-delivery.html','S1最新交付'],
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
function replaceMarkdownToc(md) {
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
    const mapped=pages.find(p=>p[0]===decoded)?.[1] || (decoded==='mylife-docs/index.html'?'index.html':null);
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
<footer class="site-footer">2026-11-16 · <a href="17-almanac-library.html">年鉴与记录库设计及实测</a> · <a href="00-guide.html">当前范围与阅读说明</a></footer><script src="assets/site.js"></script></body></html>\n`;
}
export function buildDocumentation() {
  fs.mkdirSync(outDir,{recursive:true});
  fs.mkdirSync(path.join(outDir,'prototypes'),{recursive:true});
  fs.copyFileSync(path.join(docsDir,'prototypes/curved-journey.html'),path.join(outDir,'prototypes/curved-journey.html'));
  for(const [mdFile,htmlFile,label] of pages){
    const source=path.join(docsDir,mdFile),previous=fs.readFileSync(source,'utf8');
    const md=replaceMarkdownToc(previous);
    if(md!==previous)fs.writeFileSync(source,md);
    fs.writeFileSync(path.join(outDir,htmlFile),renderPageLayout(label,htmlFile,renderMarkdownBody(md),collectHeadings(md)));
  }
  const body=`<div class="doc-head"><p class="doc-kicker">MYLIFE · 当前设计基线</p><h1>把人生留住，慢慢翻阅。</h1><p class="lede">当前专注轻量 Web 第一版：真实记录、沉浸式时间线、日记编辑预览、双主题与私人数据保护。</p></div>
<h2 id="scope">第一版小而完整</h2><p>三类记录 + 曲折年/月/日长廊与日期阅读（四级聚合）+ 日记预览 + 基础照片 + 文字 JSON 导出。V1.2已有分层长廊；V1.3的S1已改为同一坐标上的滚轮连续缩放和一屏回顾，实际验证及限制见<a href="16-immersive-delivery.html">最新交付记录</a>。</p><p>复杂知识库、全局搜索、自助恢复及桌面版后移。年度心路为S2可选增强：手动上下调整、统一保存，尚待实施，不阻塞S1。装饰路径与用户自述区分，不自动评价人生。</p>
<p><strong>2026-11-16 体验设计：</strong><a href="17-almanac-library.html">私人年鉴与记录库</a>收录登录和记录库概念稿、日夜色板、本机实测问题及下一轮验收。阅读允许自然下滚，编辑优先保障草稿和回到原处；这些更新属于待实施目标。</p>
<p>未来探索：<a href="15-life-forks.html">人生岔路小游戏</a>，以选定经历为起点的选择式平行故事，包含模板随机与AI增强路线；未排期，不属于当前S1/S2。</p>
<h2 id="reading">从这里开始阅读</h2><p>最新方案与具体实现见 <a href="14-immersive-journey.html">沉浸式连续时间线与心路编辑</a>。<a href="12-journey.html">V1.2长廊约定</a>及<a href="prototypes/curved-journey.html">旧交互预览</a>保留作历史参考，不代表新版效果。准备编码时打开 <a href="09-ai-execution.html">AI 代码改造执行任务书</a>，复制第一节的完整启动指令。旧版实施结果与验证证据见 <a href="11-delivery.html">首版交付记录</a>。</p><div class="table-wrap"><table><thead><tr><th>文档</th><th>主要用途</th></tr></thead><tbody>${pages.map(p=>`<tr><td><a href="${p[1]}">${escapeHtml(path.basename(p[0],'.md'))}</a></td><td>${p[2]}</td></tr>`).join('')}</tbody></table></div>
<h2 id="status">如何理解文档状态</h2><p>14及同步后的01/02/03/06—10定义V1.3目标；S1已按后续用户授权实施，证据见<a href="16-immersive-delivery.html">S1最新交付记录</a>；心路API和存储仍待实施。05、12保留早期评审与V1.2背景。V1.2 长廊及代表摘要已实施，本次结果与未运行项见 <a href="13-journey-delivery.html">长廊交付记录</a>。旧证据与原型不能代替新场景验证。</p><p>先看阅读指南、14最新方案、产品需求、UI 与主题，再按阶段阅读 API 和实现方案。正文由 Markdown 同步生成。</p>`;
  fs.writeFileSync(path.join(outDir,'index.html'),renderPageLayout('文档首页','index.html',body,[{depth:2,id:'scope',text:'第一版小而完整'},{depth:2,id:'reading',text:'从这里开始阅读'},{depth:2,id:'status',text:'文档状态'}]));
  console.log(`Generated ${pages.length} documents and index from Markdown.`);
}
if(process.argv[1]&&path.resolve(process.argv[1])===fileURLToPath(import.meta.url))buildDocumentation();
