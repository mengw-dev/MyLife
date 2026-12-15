<script setup lang="ts">
import { computed, reactive, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElButton, ElForm, ElFormItem, ElInput, ElMessage } from 'element-plus'
import type { FormInstance, FormRules } from 'element-plus'
import { PATHS } from '@/shared/constants/paths'
import { authApi } from '../api/auth.api'
import AuthSpread from '../components/AuthSpread.vue'
import { validatePasswordLength } from '../utils/password'

const router = useRouter()
const route = useRoute()
const loginLink = computed(() => ({ path: PATHS.login, query: { redirect: route.query.redirect } }))
const form = reactive({ username: '', recoveryCode: '', newPassword: '', confirmation: '' })
const formRef = ref<FormInstance>()
const busy = ref(false)
const rules: FormRules = {
  username: [{ required: true, pattern: /^[a-zA-Z0-9_]{4,20}$/, message: '请输入登录用户名', trigger: 'blur' }],
  recoveryCode: [{ required: true, pattern: /^[A-Za-z0-9_-]{43}$/, message: '请输入完整的恢复码', trigger: 'blur' }],
  newPassword: [
    { required: true, message: '请输入新密码', trigger: 'blur' },
    { validator: validatePasswordLength, trigger: 'blur' },
  ],
  confirmation: [{ required: true, message: '请再次输入新密码', trigger: 'blur' }, {
    validator: (_rule, value, done) => done(value === form.newPassword ? undefined : new Error('两次输入的新密码不一致')),
    trigger: 'blur',
  }],
}

async function resetPassword() {
  if (busy.value) return
  busy.value = true
  try {
    if (!await formRef.value?.validate().catch(() => false)) return
    await authApi.resetPassword({
      username: form.username,
      recoveryCode: form.recoveryCode,
      newPassword: form.newPassword,
    })
    ElMessage.success('密码已重设，请重新登录')
    await router.replace(loginLink.value)
  } catch {
    // 接口错误由请求层显示。
  } finally {
    busy.value = false
  }
}
</script>

<template>
  <AuthSpread title="找回密码">
    <ElForm ref="formRef" :model="form" :rules="rules" label-position="top" @submit.prevent="resetPassword">
      <ElFormItem label="用户名" prop="username">
        <ElInput v-model.trim="form.username" autocomplete="username" />
      </ElFormItem>
      <ElFormItem label="恢复码" prop="recoveryCode">
        <ElInput placeholder="填写保存的一次性恢复码" v-model.trim="form.recoveryCode" type="password" show-password autocomplete="off" />
      </ElFormItem>
      <ElFormItem label="新密码" prop="newPassword">
        <ElInput placeholder="8–64 个字符" v-model="form.newPassword" type="password" show-password autocomplete="new-password" />
      </ElFormItem>
      <ElFormItem label="确认新密码" prop="confirmation">
        <ElInput placeholder="再次输入新密码" v-model="form.confirmation" type="password" show-password autocomplete="new-password" />
      </ElFormItem>
      <ElButton class="submit-btn" native-type="submit" type="primary" :loading="busy">重设密码</ElButton>
    </ElForm>
    <nav class="auth-links recovery-return"><RouterLink :to="loginLink">返回登录</RouterLink></nav>
  </AuthSpread>
</template>

<style scoped>
@media(min-width:681px) { .auth-links.recovery-return { display:none; } }
</style>
