<script setup lang="ts">
import { computed, reactive, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElForm, ElFormItem, ElInput, ElButton, ElMessage } from 'element-plus'
import type { FormInstance, FormRules } from 'element-plus'
import { useAuthStore } from '@/stores/auth'
import { PATHS } from '@/shared/constants/paths'

import { validatePasswordLength } from '../utils/password'
import AuthSpread from '../components/AuthSpread.vue'

const auth = useAuthStore()
const router = useRouter()
const route = useRoute()
const loginLink = computed(() => ({ path: PATHS.login, query: { redirect: route.query.redirect } }))

const form = reactive({ username: '', password: '', confirm: '', nickname: '' })
const formRef = ref<FormInstance>()
const submitting = ref(false)

const rules: FormRules = {
  username: [
    { required: true, message: '请输入用户名', trigger: 'blur' },
    { pattern: /^[a-zA-Z0-9_]{4,20}$/, message: '4-20 位字母、数字或下划线', trigger: 'blur' },
  ],
  password: [
    { required: true, message: '请输入密码', trigger: 'blur' },
    { validator: validatePasswordLength, trigger: 'blur' },
  ],
  confirm: [
    { required: true, message: '请再次输入密码', trigger: 'blur' },
    {
      validator: (_r, v, cb) => (v === form.password ? cb() : cb(new Error('两次输入的密码不一致'))),
      trigger: 'blur',
    },
  ],
}

async function submitRegistration() {
  if (submitting.value) return
  const valid = await formRef.value?.validate().catch(() => false)
  if (!valid) return
  submitting.value = true
  try {
    await auth.register(form.username, form.password, form.nickname || undefined)
    ElMessage.success('账号已创建，请登录')
    await router.replace(loginLink.value)
  } catch {
    // 统一拦截器已提示
  } finally {
    submitting.value = false
  }
}
</script>

<template>
  <AuthSpread title="创建账号">
      <ElForm ref="formRef" :model="form" :rules="rules" label-position="top" @submit.prevent="submitRegistration">
        <ElFormItem label="用户名" prop="username">
          <ElInput v-model="form.username" aria-describedby="username-hint" autocomplete="username" />
          <p id="username-hint" class="field-hint">用于登录，支持 4–20 位字母、数字或下划线。</p>
        </ElFormItem>
        <ElFormItem label="昵称（可选）" prop="nickname">
          <ElInput v-model="form.nickname" placeholder="年鉴中显示的名字" autocomplete="nickname" maxlength="64" />
        </ElFormItem>
        <ElFormItem label="密码" prop="password">
          <ElInput v-model="form.password" type="password" show-password aria-describedby="password-hint" autocomplete="new-password" />
          <p id="password-hint" class="field-hint">8–64 个字符</p>
        </ElFormItem>
        <ElFormItem label="确认密码" prop="confirm">
          <ElInput v-model="form.confirm" type="password" show-password autocomplete="new-password" />
        </ElFormItem>
        <ElButton class="submit-btn" type="primary" :loading="submitting" native-type="submit">创建账号</ElButton>
      </ElForm>

      <nav class="auth-links"><span>已有账号？ <RouterLink :to="loginLink">登录</RouterLink></span></nav>
  </AuthSpread>
</template>
