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
import { authApi } from '../api/auth.api'
import AuthSpread from '../components/AuthSpread.vue'

const auth = useAuthStore()
const router = useRouter()
const route = useRoute()

/** 是否 Mock 演示模式（模板中不能直接写 import.meta） */
const isMock = import.meta.env.DEV && import.meta.env.VITE_USE_MOCK === 'true'

const form = reactive({ username: '', password: '' })
const formRef = ref<FormInstance>()
const submitting = ref(false)
const registrationOpen = ref(false)

onMounted(async () => {
  const status = await authApi.registrationStatus().catch(() => null)
  registrationOpen.value = status?.enabled ?? false
})

const rules: FormRules = {
  username: [{ required: true, message: '请输入用户名', trigger: 'blur' }],
  password: [{ required: true, message: '请输入密码', trigger: 'blur' }],
}

async function submitLogin() {
  if (submitting.value) return
  const valid = await formRef.value?.validate().catch(() => false)
  if (!valid) return
  submitting.value = true
  try {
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
</script>

<template>
  <AuthSpread title="登录" demo-path="/demo/year/2023/month/4?center=2023-04-16&amp;scale=55">
      <ElForm ref="formRef" :model="form" :rules="rules" label-position="top" @submit.prevent="submitLogin">
        <ElFormItem label="用户名" prop="username">
          <ElInput v-model="form.username" placeholder="用户名" autocomplete="username" />
        </ElFormItem>
        <ElFormItem label="密码" prop="password">
          <ElInput v-model="form.password" type="password" show-password placeholder="密码" autocomplete="current-password" />
        </ElFormItem>
        <ElButton class="submit-btn" native-type="submit" type="primary" :loading="submitting">登录</ElButton>
      </ElForm>

      <nav v-if="registrationOpen" class="auth-links">
        <RouterLink :to="{ path: PATHS.register, query: { redirect: route.query.redirect } }">创建账号</RouterLink>
      </nav>
      <p v-if="isMock" class="mock-hint">演示账号：demo / 12345678</p>
  </AuthSpread>
</template>
