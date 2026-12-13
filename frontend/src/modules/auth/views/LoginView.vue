<script setup lang="ts">
/**
 * 登录页：进入 MyLife 的门。
 */
import { onMounted, reactive, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElForm, ElFormItem, ElInput, ElButton } from 'element-plus'
import type { FormInstance, FormRules } from 'element-plus'
import { useAuthStore } from '@/stores/auth'
import { PATHS } from '@/shared/constants/paths'
import { authApi, type TrialTemplates } from '../api/auth.api'
import AuthSpread from '../components/AuthSpread.vue'

const auth = useAuthStore()
const router = useRouter()
const route = useRoute()

const form = reactive({ username: '', password: '' })
const formRef = ref<FormInstance>()
const submitting = ref(false)
const registrationOpen = ref(false)
const trials = ref<TrialTemplates | null>(null)
const selectedTemplate = ref<string | null>(null)
const startingTrial = ref(false)

onMounted(() => {
  void authApi.registrationStatus().then(status => {
    registrationOpen.value = status.enabled
  }).catch(() => { registrationOpen.value = false })
  void authApi.trialTemplates().then(status => {
    trials.value = status
    selectedTemplate.value = status.templates[0]?.key ?? null
  }).catch(() => { trials.value = null })
})

const rules: FormRules = {
  username: [{ required: true, message: '请输入用户名', trigger: 'blur' }],
  password: [{ required: true, message: '请输入密码', trigger: 'blur' }],
}

async function submitLogin() {
  if (submitting.value || startingTrial.value) return
  submitting.value = true
  try {
    const valid = await formRef.value?.validate().catch(() => false)
    if (!valid) {
      formRef.value?.$el.querySelector('.is-error input')?.focus()
      return
    }
    await auth.login(form.username, form.password)
    const target = route.query.redirect
    const redirect = typeof target === 'string' && /^\/(timeline|manage|account|search)(?:[/?#]|$)/.test(target) ? target : PATHS.timeline
    await router.replace(redirect)
  } catch {
    // 错误提示由 http 拦截器统一处理
  } finally {
    submitting.value = false
  }
}

async function submitTrial() {
  const templateKey = selectedTemplate.value
  if (templateKey === null || submitting.value || startingTrial.value) return
  startingTrial.value = true
  try {
    await auth.startTrial(templateKey || undefined)
    await router.replace(PATHS.timeline)
  } catch {
    // 错误由请求层统一显示。
  } finally {
    startingTrial.value = false
  }
}
</script>

<template>
  <AuthSpread title="登录" layout="login">
    <ElForm
      ref="formRef"
      :model="form"
      :rules="rules"
      label-position="top"
      hide-required-asterisk
      @submit.prevent="submitLogin"
    >
      <ElFormItem label="用户名" prop="username">
        <ElInput v-model="form.username" placeholder="请输入用户名" autocomplete="username" aria-required="true" />
      </ElFormItem>
      <ElFormItem label="密码" prop="password">
        <ElInput
          v-model="form.password" placeholder="请输入密码"
          type="password"
          show-password
          autocomplete="current-password"
          aria-required="true"
        />
      </ElFormItem>
      <ElButton class="submit-btn" native-type="submit" type="primary" :loading="submitting" :disabled="startingTrial">
        登录
      </ElButton>
    </ElForm>

    <nav class="auth-links" aria-label="账号帮助">
      <RouterLink :to="{ path: PATHS.recoverPassword, query: { redirect: route.query.redirect } }">忘记密码？</RouterLink>
      <RouterLink v-if="registrationOpen" :to="{ path: PATHS.register, query: { redirect: route.query.redirect } }">创建账号</RouterLink>
    </nav>

    <details v-if="trials?.enabled && trials.templates.length">
      <summary class="disclosure-row">体验示例年鉴</summary>
      <form class="trial-entry" @submit.prevent="submitTrial">

      <div class="trial-select">
        <select
          id="trial-template" aria-label="体验模板"
          v-model="selectedTemplate"
          :class="{ 'is-placeholder': selectedTemplate === null }"
          :disabled="startingTrial || submitting"
        >
          <option :value="null" disabled>请选择模板</option>
          <option v-for="template in trials.templates" :key="template.key" :value="template.key">
            {{ template.name }}
          </option>
          <option value="">随机选择</option>
        </select>
      </div>
      <ElButton
        class="trial-submit"
        native-type="submit"
        :loading="startingTrial"
        :disabled="selectedTemplate === null || submitting"
        aria-describedby="trial-lifetime"
      >
        开始体验
      </ElButton>
      <p id="trial-lifetime">退出或长时间无操作后，本次体验数据会被清除。</p>
      </form>
    </details>
  </AuthSpread>
</template>

<style scoped>
.auth-links {
  display: flex;
  justify-content: space-between;
  align-items: center;
  gap: 8px 16px;
  flex-wrap: wrap;
}

.trial-entry {
  display: grid;
  gap: 10px;
  grid-template-columns: minmax(0, 1fr);
  align-items: center;
}

.trial-entry label {
  color: var(--ink-2);
  font-size: 14px;
  font-weight: 500;
}

.trial-select {
  position: relative;
  min-width: 0;
}

.trial-select::after {
  content: '';
  position: absolute;
  top: calc(50% - 5px);
  inset-inline-end: 16px;
  width: 7px;
  height: 7px;
  border: solid var(--muted);
  border-width: 0 1.5px 1.5px 0;
  transform: rotate(45deg);
  pointer-events: none;
}

.trial-select select {
  display: block;
  width: 100%;
  min-height: 46px;
  padding-inline: 12px 38px;
  appearance: none;
  border: 1px solid var(--line-strong);
  border-radius: 10px;
  background: var(--bg);
  color: var(--ink);
  font: inherit;
  font-size: 14px;
  text-overflow: ellipsis;
}

.trial-select .is-placeholder {
  color: var(--muted);
}

.trial-select select:not(:disabled) {
  cursor: pointer;
}

.trial-select option {
  color: var(--ink);
  background: var(--surface);
}

.trial-submit {
  min-height: 44px;
  border-color: var(--line-strong);
  border-radius: 9px;
  background: var(--accent-soft);
  font-weight: 600;
}

.trial-submit:not(:disabled) {
  color: var(--ink);
}

.trial-submit:not(:disabled):is(:hover, :focus-visible) {
  border-color: var(--accent);
  background: var(--bg-soft);
}

.trial-entry p {
  text-align: center;
  margin: 0;
  color: var(--muted);
  font-size: 12px;
  line-height: 1.5;
}
details { border-top:1px solid var(--line); margin-top:16px; padding-top:8px; }
.trial-entry .trial-submit { margin:0; width:100%; }
</style>
