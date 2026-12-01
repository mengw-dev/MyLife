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
    if (!valid) return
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
        <ElInput v-model="form.username" autocomplete="username" aria-required="true" />
      </ElFormItem>
      <ElFormItem label="密码" prop="password">
        <ElInput
          v-model="form.password"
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

    <form v-if="trials?.enabled && trials.templates.length" class="trial-entry" @submit.prevent="submitTrial">
      <fieldset class="trial-options" :disabled="startingTrial || submitting">
        <legend>体验模板</legend>
        <div class="trial-choices">
          <label v-for="template in trials.templates" :key="template.key" class="trial-choice">
            <input v-model="selectedTemplate" type="radio" name="trial-template" :value="template.key" />
            <span>{{ template.name }}</span>
          </label>
          <label class="trial-choice">
            <input v-model="selectedTemplate" type="radio" name="trial-template" value="" />
            <span>随机选择</span>
          </label>
        </div>
      </fieldset>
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
  margin-top: 24px;
  padding: clamp(12px, 2.2vw, 18px);
  border: 1px solid var(--line);
  border-radius: 16px;
  background: color-mix(in srgb, var(--accent-soft) 28%, var(--bg));
}

.trial-options {
  min-inline-size: 0;
  margin: 0;
  padding: 0;
  border: 0;
}

.trial-options legend {
  padding: 0;
  margin-bottom: 10px;
  color: var(--ink);
  font-size: 15px;
  font-weight: 600;
}

.trial-choices {
  display: grid;
  gap: 6px;
}

.trial-choice {
  display: flex;
  align-items: center;
  gap: 10px;
  min-height: 44px;
  padding: 7px 10px;
  border: 1px solid var(--line);
  border-radius: 9px;
  background: var(--surface);
  color: var(--ink-2);
  font-size: 14px;
  line-height: 1.5;
  overflow-wrap: anywhere;
  cursor: pointer;
}

.trial-choice:is(:hover, :has(input:checked)) {
  border-color: var(--accent);
}

.trial-choice:has(input:checked) {
  background: var(--accent-soft);
  color: var(--ink);
}

.trial-choice input {
  flex: none;
  width: 16px;
  height: 16px;
  margin: 0;
  accent-color: var(--accent);
}

.trial-options:disabled .trial-choice {
  cursor: default;
}

.trial-submit {
  min-height: 44px;
  border-color: var(--line-strong);
  border-radius: 9px;
  background: var(--surface);
  font-weight: 600;
}

.trial-submit:not(:disabled) {
  color: var(--ink);
}

.trial-submit:not(:disabled):is(:hover, :focus-visible) {
  border-color: var(--accent);
  background: var(--accent-soft);
}

.trial-entry p {
  margin: 0;
  color: var(--muted);
  font-size: 12px;
  line-height: 1.5;
}
</style>
