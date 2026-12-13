<script setup lang="ts">
import { PATHS } from '@/shared/constants/paths'
import AppBackButton from '@/shared/components/AppBackButton.vue'

const email = import.meta.env.VITE_SUPPORT_EMAIL?.trim()
const contact = email && /^[A-Za-z0-9._+-]+@[A-Za-z0-9.-]+\.[A-Za-z]{2,}$/.test(email) ? email : ''
</script>

<template>
  <main class="privacy-page">
    <header class="privacy-masthead">
      <RouterLink :to="PATHS.timeline" class="wordmark">MyLife</RouterLink>
      <AppBackButton />
    </header>
    <article class="privacy-sheet">
      <span class="privacy-kicker">MyLife　/　私人年鉴</span>
      <h1>隐私与数据</h1>
      <p class="privacy-intro">你的记录属于你。这里说明它们如何被保存、下载与删除。</p>
      <section>
        <h2>私人资料</h2>
        <p>日记、笔记、照片及其它个人记录通过你的登录账号访问。请妥善保存密码和恢复码。</p>
      </section>
      <section>
        <h2>下载与备份</h2>
        <p>打开账号菜单中的「导出记录」，可以按条件下载 JSON 或 Markdown 文字记录。普通账号还可以下载包含原图的完整 ZIP，并在「设置 → 个人资料」导入备份。</p>
      </section>
      <section>
        <h2>删除与恢复</h2>
        <p>普通账号删除日记、笔记、学习记录或重要事件后，30 天内可以从「记录库 → 整理选项 → 最近删除」恢复。彻底删除后无法恢复。</p>
        <p>注销账号会删除账号和在线记录，包括最近删除中的内容。照片文件随后由后台清理。备份副本不会随注销立即删除，保留时间取决于站点的备份策略。</p>
      </section>
      <section>
        <h2>临时体验</h2>
        <p>体验模板使用示例内容。退出体验或空闲到期后，本次体验写入的数据会进入清理流程。</p>
      </section>
      <section>
        <h2>问题反馈</h2>
        <p v-if="contact"><a :href="'mailto:' + contact">{{ contact }}</a></p>
        <p v-else>邀请内测期间，可联系邀请你使用 MyLife 的站点维护者。</p>
      </section>
    </article>
  </main>
</template>

<style scoped>
.privacy-page { width:min(900px,calc(100% - 32px)); margin-inline:auto; padding-bottom:64px; }
.privacy-masthead { display:flex; align-items:center; justify-content:space-between; min-height:var(--header-height); border-bottom:1px solid var(--line); }
.wordmark { color:var(--ink); font:italic 650 28px/1 Georgia,serif; letter-spacing:-.8px; }
.privacy-sheet { margin-top:clamp(26px,5vh,48px); padding:clamp(26px,5vw,54px); border:1px solid var(--line); border-radius:24px; background:var(--surface); box-shadow:var(--shadow-card); }
.privacy-kicker { color:var(--warm); font:600 9px/1.5 var(--font-sans); letter-spacing:.17em; }
.privacy-sheet h1 { margin:10px 0 12px; font:600 clamp(32px,5vw,46px)/1.25 var(--font-serif); letter-spacing:-.04em; }
.privacy-intro { padding-bottom:26px; color:var(--ink-2); font:400 15px/1.85 var(--font-sans); }
.privacy-sheet section { padding-block:22px; border-top:1px solid var(--line); }
.privacy-sheet h2 { margin-bottom:8px; font:600 19px/1.5 var(--font-serif); }
.privacy-sheet section p { color:var(--muted); line-height:1.9; overflow-wrap:anywhere; }
.privacy-sheet a { text-decoration:underline; text-underline-offset:4px; }
.privacy-sheet section p + p { margin-top:12px; }
</style>
