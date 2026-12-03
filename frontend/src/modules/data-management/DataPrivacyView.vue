<script setup lang="ts">
import { PATHS } from '@/shared/constants/paths'

const email = import.meta.env.VITE_SUPPORT_EMAIL?.trim()
const contact = email && /^[A-Za-z0-9._+-]+@[A-Za-z0-9.-]+\.[A-Za-z]{2,}$/.test(email) ? email : ''
</script>

<template>
  <main class="data-privacy">
    <RouterLink :to="PATHS.timeline">返回年鉴</RouterLink>
    <h1>隐私与数据</h1>
    <h2>私人资料</h2>
    <p>日记、笔记、照片及其它个人记录通过你的登录账号访问。请妥善保存密码和恢复码。</p>
    <h2>下载与删除</h2>
    <p>在账号菜单的「导出记录」可以下载文字 JSON 或包含原图的 ZIP。普通账号删除的日记、笔记、学习记录和事件可在「记录库 → 整理选项 → 最近删除」保留 30 天。注销会删除账号及在线记录（包括最近删除），照片文件随后台清理。运维备份中的旧副本随站点备份保留期轮换清理。</p>
    <h2>临时体验</h2>
    <p>体验模板使用示例内容。退出体验或空闲到期后，本次体验写入的数据会进入清理流程。</p>
    <h2>问题反馈</h2>
    <p v-if="contact"><a :href="'mailto:' + contact">{{ contact }}</a></p>
    <p v-else>邀请内测期间，可联系邀请你使用 MyLife 的站点维护者。</p>
  </main>
</template>

<style scoped>
.data-privacy { max-width: 44rem; margin-inline: auto; padding: 36px 24px 64px; line-height: 1.75; }
.data-privacy h1 { margin-block: 26px 18px; font-family: var(--font-serif); }
.data-privacy h2 { margin-block: 22px 5px; font-size: 1.1rem; }
.data-privacy p { margin: 0; color: var(--muted); overflow-wrap: anywhere; }
</style>
