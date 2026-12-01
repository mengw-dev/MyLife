<script setup lang="ts">
/**
 * 登录页：进入 MyLife 的门。
 */
import { computed, onMounted, reactive, ref } from 'vue'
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
const selectedTemplate = ref('')
const onlyTemplate = computed(() => trials.value?.templates.length === 1 ? trials.value.templates[0] : undefined)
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
  if (submitting.value || startingTrial.value) return
  startingTrial.value = true
  try {
    await auth.startTrial(onlyTemplate.value?.key || selectedTemplate.value || undefined)
    await router.replace(PATHS.timeline)
  } catch {
    // 错误由请求层统一显示。
  } finally {
    startingTrial.value = false
  }
}
</script>

<template>
  <AuthSpread title="登录">
      <ElForm ref="formRef" :model="form" :rules="rules" label-position="top" @submit.prevent="submitLogin">
        <ElFormItem label="用户名" prop="username">
          <ElInput v-model="form.username" placeholder="用户名" autocomplete="username" />
        </ElFormItem>
        <ElFormItem label="密码" prop="password">
          <ElInput v-model="form.password" type="password" show-password placeholder="密码" autocomplete="current-password" />
        </ElFormItem>
        <ElButton class="submit-btn" native-type="submit" type="primary" :loading="submitting" :disabled="startingTrial">登录</ElButton>
      </ElForm>

      <nav class="auth-links">
        <RouterLink :to="{ path: PATHS.recoverPassword, query: { redirect: route.query.redirect } }">忘记密码？</RouterLink>
        <RouterLink v-if="registrationOpen" :to="{ path: PATHS.register, query: { redirect: route.query.redirect } }">创建账号</RouterLink>
        <RouterLink :to="PATHS.dataPrivacy">隐私与数据</RouterLink>
      </nav>
      <form v-if="trials?.enabled && trials.templates.length" class="trial-entry" @submit.prevent="submitTrial">
        <template v-if="!onlyTemplate">
          <label for="trial-template">体验模板</label>
          <select id="trial-template" v-model="selectedTemplate" :disabled="startingTrial || submitting">
            <option value="">随机选择</option>
            <option v-for="template in trials.templates" :key="template.key" :value="template.key">
              {{ template.name }}
            </option>
          </select>
        </template>
        <ElButton
          native-type="submit"
          :loading="startingTrial"
          :disabled="submitting"
        >
          {{ onlyTemplate?.key === 'college-life' ? '体验大学四年' : '开始体验' }}
        </ElButton>
        <p>退出或长时间无操作后，体验数据会被清除。</p>
      </form>
  </AuthSpread>
</template>

<style scoped>
.auth-links { display: flex; justify-content: center; gap: 16px; flex-wrap: wrap; }

.trial-entry {
  display: grid;
  gap: 8px;
  margin-top: 22px;
  padding-top: 18px;
  border-top: 1px solid var(--line);
}

.trial-entry label {
  font-size: 14px;
  font-weight: 500;
}

.trial-entry select {
  width: 100%;
  min-height: 44px;
  padding-inline: 10px;
  border: 1px solid var(--line);
  border-radius: 6px;
  color: var(--ink);
  background: var(--bg);
  font: inherit;
}

.trial-entry button { min-height: 44px; }
.trial-entry p { margin: 0; color: var(--muted); font-size: 13px; }
</style>
