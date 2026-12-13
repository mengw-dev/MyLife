<script setup lang="ts">
import { Key } from '@element-plus/icons-vue'
import { ref } from 'vue'
import { ElButton, ElInput } from 'element-plus'
import { authApi } from '@/modules/auth/api/auth.api'
import AppDialog from '@/shared/components/AppDialog.vue'
import { useAuthStore } from '@/stores/auth'

const auth = useAuthStore()
const visible = ref(false)
const password = ref('')
const recoveryCode = ref('')
const busy = ref(false)
const copyStatus = ref('')

function close() {
  if (busy.value) return
  visible.value = false
  password.value = ''
  recoveryCode.value = ''
  copyStatus.value = ''
}

async function issueCode() {
  if (busy.value || !password.value) return
  const generation = auth.generation
  busy.value = true
  try {
    const result = await authApi.issueRecoveryCode(password.value)
    if (generation === auth.generation) recoveryCode.value = result.recoveryCode
  } catch {
    // 接口错误由请求层显示。
  } finally {
    password.value = ''
    busy.value = false
  }
}

async function copyCode() {
  try {
    await navigator.clipboard.writeText(recoveryCode.value)
    copyStatus.value = '恢复码已复制。'
  } catch {
    copyStatus.value = '请选中恢复码并手动复制。'
  }
}
</script>

<template>
  <div>
    <Key class="setting-icon" aria-hidden="true" />
    <div><h3>密码恢复码</h3><p>提前保存一次性恢复码，忘记密码时可用它重设。</p></div>
    <button type="button" class="workspace-action" @click="visible = true">生成恢复码</button>
    <AppDialog :icon="Key" :visible="visible" :busy="busy" title="密码恢复码" width="460px" @close="close">
      <form v-if="!recoveryCode" @submit.prevent="issueCode">
        <p>生成后会替换原恢复码。请准备好密码管理器或其他私密保存位置。</p>
        <label class="recovery-field">当前密码
          <ElInput v-model="password" type="password" show-password autocomplete="current-password" :disabled="busy" />
        </label>
        <div class="dialog-actions">
          <ElButton :disabled="busy" @click="close">取消</ElButton>
          <ElButton native-type="submit" type="primary" :loading="busy" :disabled="!password">生成恢复码</ElButton>
        </div>
      </form>
      <div v-else>
        <p>请现在保存恢复码。重设密码或修改密码后，此恢复码会失效。</p>
        <label class="recovery-field">一次性恢复码
          <ElInput :model-value="recoveryCode" readonly autocomplete="off" />
        </label>
        <ElButton @click="copyCode">复制恢复码</ElButton>
        <p v-if="copyStatus" role="status">{{ copyStatus }}</p>
      </div>
    </AppDialog>
  </div>
</template>

<style scoped>
h3 { margin: 0; }
p { margin: 4px 0 0; color: var(--muted); font-size: 14px; }
.recovery-field { display: grid; gap: 8px; margin-block: 16px; }
</style>
