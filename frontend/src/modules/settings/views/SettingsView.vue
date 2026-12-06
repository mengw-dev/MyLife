<script setup lang="ts">
import '@/styles/workspace.css'
/**
 * 个人设置：账号信息 + 修改密码 + 注销账号。
 */
import { computed, reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElButton, ElForm, ElFormItem, ElInput, ElMessage, ElMessageBox } from 'element-plus'
import type { FormInstance, FormRules } from 'element-plus'
import { validatePasswordLength } from '@/modules/auth/utils/password'
import { useSessionExit } from '@/modules/auth/composables/useSessionExit'
import { useAuthStore } from '@/stores/auth'
import { authApi } from '@/modules/auth/api/auth.api'
import AppDialog from '@/shared/components/AppDialog.vue'
import AccountAvatar from '@/shared/components/AccountAvatar.vue'
import AppearanceFields from '@/shared/components/AppearanceFields.vue'
import { useTheme } from '@/shared/composables/useTheme'
import TimelineScenePicker from '@/modules/timeline/components/TimelineScenePicker.vue'
import { PATHS } from '@/shared/constants/paths'
import { toDateKey } from '@/shared/utils/date'
import ReadingPreferences from '../components/ReadingPreferences.vue'
import RecoveryCodeSetting from '../components/RecoveryCodeSetting.vue'

const auth = useAuthStore()
const router = useRouter()
const { exitSession, exiting } = useSessionExit()
const { night, setNight } = useTheme()
const nightOptions = [
  { value: 'plum', label: '墨紫' },
  { value: 'warm', label: '暖棕' },
  { value: 'neutral', label: '中性' },
] as const

const createdAt = computed(() => (auth.user ? toDateKey(new Date(auth.user.createdAt)) : ''))

const pwdFormRef = ref<FormInstance>()
const pwdForm = reactive({ oldPassword: '', newPassword: '', confirmPassword: '' })
const changing = ref(false)

const editingName = ref(false)
const nickname = ref('')
const savingName = ref(false)
function openNicknameEditor() {
  nickname.value = auth.displayName
  editingName.value = true
}
async function saveNickname() {
  if (!nickname.value.trim() || savingName.value) return
  savingName.value = true
  const generation = auth.generation
  try {
    const user = await authApi.updateNickname(nickname.value.trim())
    if (generation !== auth.generation) return
    auth.user = user
    editingName.value = false
    ElMessage.success('昵称已保存')
  } catch { /* Request errors are displayed by the API layer. */ }
  finally { savingName.value = false }
}

const passwordOpen = ref(false)
function closePassword() {
  if (changing.value) return
  passwordOpen.value = false
  Object.assign(pwdForm, { oldPassword: '', newPassword: '', confirmPassword: '' })
  pwdFormRef.value?.clearValidate()
}

const pwdRules: FormRules = {
  oldPassword: [{ required: true, message: '请输入原密码', trigger: 'blur' }],
  newPassword: [
    { required: true, message: '请输入新密码', trigger: 'blur' },
    { validator: validatePasswordLength, trigger: 'blur' },
  ],
  confirmPassword: [
    { required: true, message: '请再次输入新密码', trigger: 'blur' },
    { validator: (_rule, value, done) => done(value === pwdForm.newPassword ? undefined : new Error('两次输入的新密码不一致')), trigger: 'blur' },
  ],
}

/** 清除本地登录态（成功后统一跳登录，忽略二次登出错误） */
function clearSession() { auth.setSession(null) }

async function changePassword() {
  if (changing.value) return
  const valid = await pwdFormRef.value?.validate().catch(() => false)
  if (!valid) return
  changing.value = true
  try {
    await authApi.changePassword({ oldPassword: pwdForm.oldPassword, newPassword: pwdForm.newPassword })
    ElMessage.success('密码已修改，请重新登录')
    await clearSession()
    router.replace(PATHS.login)
  } catch {
    // 错误提示由拦截器统一处理
  } finally {
    changing.value = false
  }
}

async function deleteAccount() {
  try {
    await ElMessageBox.confirm('确定要注销账号吗？注销后所有数据将被删除且无法恢复。', '注销账号', {
      type: 'warning',
      confirmButtonText: '继续',
      cancelButtonText: '取消',
    })
  } catch {
    return
  }
  try {
    await ElMessageBox.confirm('再次确认：真的要注销账号吗？此操作无法撤销。', '最后确认', {
      type: 'error',
      confirmButtonText: '确认注销',
      cancelButtonText: '取消',
    })
  } catch {
    return
  }
  try {
    await authApi.deleteAccount()
    ElMessage.success('账号已注销')
    await clearSession()
    router.replace(PATHS.login)
  } catch {
    // 错误提示由拦截器统一处理
  }
}
</script>

<template>
  <section class="app-page account-page scroll-page">
    <header class="workspace-heading"><h1>设置</h1></header>
    <AppDialog :visible="editingName" :busy="savingName" title="修改昵称" width="380px" @close="editingName = false">
      <form @submit.prevent="saveNickname">
        <label>昵称<ElInput v-model="nickname" maxlength="64" autofocus :disabled="savingName" /></label>
        <div class="dialog-actions"><ElButton :disabled="savingName" @click="editingName = false">取消</ElButton>
          <ElButton type="primary" native-type="submit" :loading="savingName" :disabled="!nickname.trim()">保存昵称</ElButton></div>
      </form>
    </AppDialog>
    <div class="settings-sections scroll-content" role="region" tabindex="0" aria-label="设置内容">
      <section class="settings-panel">
        <h2>外观与阅读</h2>
        <p class="panel-hint">决定这本书的纸色、夜色与阅读节奏。</p>
        <AppearanceFields preview />
        <div class="pref-row">
          <div><h3>夜色底纹</h3><p>仅深色模式生效；强调色保持不变。</p></div>
          <fieldset class="night-options" aria-label="夜色底纹">
            <label v-for="option in nightOptions" :key="option.value">
              <input type="radio" name="night-tint" :value="option.value" :checked="night === option.value" @change="setNight(option.value)">
              <span>{{ option.label }}</span>
            </label>
          </fieldset>
        </div>
        <div class="scene-section">
          <h3>时间线场景</h3>
          <p class="panel-hint">只改变时间线的氛围背景，不影响记录内容。</p>
          <TimelineScenePicker />
        </div>
        <ReadingPreferences class="reading-controls" />
      </section>
      <section class="settings-panel">
        <h2>{{ auth.user?.trial ? '体验账号' : '账号与安全' }}</h2>
        <div class="identity">
          <AccountAvatar class="profile-avatar" />
          <div><strong>{{ auth.displayName }}</strong>
            <p v-if="auth.user?.trial">昵称仅用于本次体验。</p>
            <p v-else><span>用户名 {{ auth.user?.username }}</span><span v-if="createdAt">注册于 {{ createdAt }}</span></p>
          </div>
          <button type="button" class="workspace-action edit-name" @click="openNicknameEditor">修改昵称</button>
        </div>
        <div v-if="!auth.user?.trial" class="security-row"><div><h3>登录密码</h3><p>更改后需重新登录。</p></div>
          <button type="button" class="workspace-action" @click="passwordOpen = true">修改密码</button>
        </div>
        <RecoveryCodeSetting v-if="!auth.user?.trial" class="security-row" />
        <div v-if="!auth.user?.trial" class="security-row"><div><h3>注销账号</h3><p>永久删除账号和全部记录。</p></div>
          <button type="button" class="delete-action" aria-label="注销账号" @click="deleteAccount">注销</button>
        </div>
      </section>
      <section class="settings-panel">
        <h2>会话</h2>
        <p class="panel-hint">{{ auth.user?.trial ? '体验数据只属于本次会话。' : '离开这台设备前，记得退出登录。' }}</p>
        <div class="security-row">
          <div><h3>{{ auth.user?.trial ? '本次体验' : '当前登录' }}</h3>
            <p>{{ auth.user?.trial ? '退出或长时间无操作后，系统会清除本次体验数据。' : '退出后需重新输入密码才能进入。' }}</p></div>
          <ElButton :loading="exiting" class="exit-action" @click="exitSession">{{ auth.user?.trial ? '退出体验' : '退出登录' }}</ElButton>
        </div>
      </section>
    </div>
    <AppDialog :visible="passwordOpen" :busy="changing" title="修改密码" width="420px" @close="closePassword">
      <ElForm ref="pwdFormRef" :model="pwdForm" :rules="pwdRules" label-position="top" class="pwd-form" @submit.prevent="changePassword">
        <ElFormItem label="原密码" prop="oldPassword">
          <ElInput v-model="pwdForm.oldPassword" type="password" show-password placeholder="原密码" autocomplete="current-password" />
        </ElFormItem>
        <ElFormItem label="新密码" prop="newPassword">
          <ElInput v-model="pwdForm.newPassword" type="password" show-password aria-describedby="new-password-hint" autocomplete="new-password" />
          <p id="new-password-hint" class="field-hint">8–64 个字符</p>
        </ElFormItem>
        <ElFormItem label="确认新密码" prop="confirmPassword">
          <ElInput v-model="pwdForm.confirmPassword" type="password" show-password placeholder="再次输入新密码" autocomplete="new-password" />
        </ElFormItem>
        <div class="dialog-actions"><ElButton :disabled="changing" @click="closePassword">取消</ElButton>
          <ElButton type="primary" native-type="submit" :loading="changing">保存新密码</ElButton></div>
      </ElForm>
    </AppDialog>
  </section>
</template>

<style scoped>
.reading-controls { margin-top: 18px; padding-top: 18px; border-top: 1px solid var(--line); }
.account-page { width:100%; max-width:820px; margin-inline:auto; }
.workspace-heading { margin-bottom:18px; }
.workspace-heading h1 { font:600 clamp(27px,3vw,34px)/1.35 var(--font-serif); }
.settings-sections { display:flex; flex-direction:column; gap:16px; scrollbar-gutter:auto; }
.settings-panel { padding:clamp(18px,2.3vw,28px); border:1px solid var(--line); border-radius:16px; background:var(--surface); }
.settings-panel h2 { margin:0 0 10px; padding-bottom:10px; border-bottom:1px solid var(--line); font:600 22px/1.4 var(--font-serif); letter-spacing:-.02em; }
.panel-hint { margin:0 0 16px; color:var(--muted); font:400 13px/1.6 var(--font-sans); }
.pref-row { display:flex; align-items:center; justify-content:space-between; flex-wrap:wrap; gap:10px 16px; padding-block:12px; border-top:1px solid var(--line); margin-top:12px; }
.pref-row h3 { margin:0; font:500 15px/1.4 var(--font-sans); }
.pref-row p { margin:4px 0 0; color:var(--muted); font:400 13px/1.5 var(--font-sans); }
.night-options { display:flex; gap:3px; padding:3px; margin:0; border:1px solid var(--line); border-radius:10px; background:var(--bg); }
.night-options label { position:relative; }
.night-options input { position:absolute; inset:0; opacity:0; margin:0; width:100%; height:100%; cursor:pointer; }
.night-options span { display:flex; min-height:36px; align-items:center; padding:0 14px; border-radius:7px; color:var(--ink-2); font:500 13px/1.4 var(--font-sans); white-space:nowrap; }
.night-options :checked + span { color:var(--accent-deep); background:var(--accent-soft); font-weight:600; }
.night-options :focus-visible + span { outline:2px solid var(--accent); }
.exit-action { color:var(--danger); border-color:color-mix(in srgb,var(--danger) 45%,var(--line)); }
.scene-section { margin-top:18px; border-top:1px solid var(--line); padding-top:16px; }
.scene-section h3 { margin:0 0 10px; font:500 15px/1.5 var(--font-sans); }
@media (min-width:600px) { .scene-section :deep(.scene-picker) { grid-template-columns:repeat(4,minmax(0,1fr)); } }
@media (min-width:722px) { .settings-sections { padding-right:6px; } }
.identity { display:flex; align-items:center; gap:16px; margin:0 0 12px; padding:4px 0; overflow-wrap:anywhere; }
.profile-avatar { --account-avatar-size: 44px; }
.identity strong { font:600 19px/1.4 var(--font-sans); }
.identity p,.security-row p { margin:4px 0 0; font:14px/1.5 var(--font-sans); color:var(--muted); }
.identity > div { flex:1 1 9rem; min-width:0; }
.identity p { display:flex; flex-wrap:wrap; gap:2px 14px; }
.security-row { display:flex; align-items:center; justify-content:space-between; flex-wrap:wrap; gap:10px; padding-block:10px; }
.security-row + .security-row { border-top:1px solid var(--line); margin-top:8px; padding-top:18px; }
.security-row h3 { font:500 15px/1.4 var(--font-sans); }
.delete-action { color:var(--danger); border:1px solid color-mix(in srgb,var(--danger) 50%,var(--line)); border-radius:8px; background:transparent; padding:8px 12px; cursor:pointer; }
.dialog-actions { display:flex; justify-content:flex-end; }
.edit-name { margin-left:auto; } .identity { flex-wrap:wrap; } .dialog-actions { margin-top:14px; }
</style>
