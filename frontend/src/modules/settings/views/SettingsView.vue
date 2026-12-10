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
import ArchiveImportDialog from '@/modules/data-management/ArchiveImportDialog.vue'
import DeviceSessions from '@/modules/settings/components/DeviceSessions.vue'
import { accountArchiveAvailable } from '@/modules/data-management/api/data.api'
import AccountAvatar from '@/shared/components/AccountAvatar.vue'
import AppearanceFields from '@/shared/components/AppearanceFields.vue'
import { useTheme } from '@/shared/composables/useTheme'
import TimelineScenePicker from '@/modules/timeline/components/TimelineScenePicker.vue'
import JourneyScenery from '@/modules/timeline/components/JourneyScenery.vue'
import { timelineScene } from '@/modules/timeline/composables/useJourneyPreferences'
import { PATHS } from '@/shared/constants/paths'
import { toDateKey } from '@/shared/utils/date'
import ReadingPreferences from '../components/ReadingPreferences.vue'
import RecoveryCodeSetting from '../components/RecoveryCodeSetting.vue'

const auth = useAuthStore()
const importOpen = ref(false)
const showDevices = ref(false)
const router = useRouter()
const { exitSession, exiting } = useSessionExit()
const { night, setNight, paper, setPaper } = useTheme()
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
    <div class="settings-layout scroll-content" role="region" tabindex="0" aria-label="设置内容">
      <aside class="preview-rail" aria-label="当前外观样张">
        <div class="preview-page">
          <span class="preview-scene"><JourneyScenery :scene="timelineScene" level="year" :animated="false" /></span>
          <p class="preview-eyebrow">MY PRIVATE ALMANAC</p>
          <h2>校门外还有一段路</h2>
          <p class="preview-body">交完钥匙和校园卡，柜门还是开着。我又上楼去关了一下。周航下午还要去学院，说以后回来再吃二食堂。</p>
          <p class="preview-meta">2026-06-24 · 生活日记</p>
        </div>
        <p class="preview-hint">样张实时套用当前纸色、夜色、场景与字号。</p>
      </aside>
      <div class="settings-chapters">
        <details class="settings-panel chapter" open>
          <summary><span class="chapter-no">01</span><span class="chapter-title">外观与阅读</span><span class="chapter-hint">纸色、夜色、质感与阅读节奏</span></summary>
          <div class="chapter-body">
            <AppearanceFields preview />
            <div class="pref-row">
              <div><h3>纸面质感</h3><p>默认纸纹；喜欢干净纸面可切换平滑。</p></div>
              <fieldset class="night-options" aria-label="纸面质感">
                <label><input type="radio" name="paper-feel" value="grain" :checked="paper === 'grain'" @change="setPaper('grain')"><span>纸纹质感</span></label>
                <label><input type="radio" name="paper-feel" value="plain" :checked="paper === 'plain'" @change="setPaper('plain')"><span>平滑纸面</span></label>
              </fieldset>
            </div>
            <div class="pref-row">
              <div><h3>夜色底纹</h3><p>仅深色模式生效；强调色保持不变。</p></div>
              <fieldset class="night-options" aria-label="夜色底纹">
                <label v-for="option in nightOptions" :key="option.value">
                  <input type="radio" name="night-tint" :value="option.value" :checked="night === option.value" @change="setNight(option.value)">
                  <span>{{ option.label }}</span>
                </label>
              </fieldset>
            </div>
            <ReadingPreferences class="reading-controls" />
          </div>
        </details>
        <details class="settings-panel chapter">
          <summary><span class="chapter-no">02</span><span class="chapter-title">时间线场景</span><span class="chapter-hint">只改氛围背景，不改记录</span></summary>
          <div class="chapter-body">
            <p class="panel-hint">只改变时间线的氛围背景，不影响记录内容。</p>
            <TimelineScenePicker />
          </div>
        </details>
        <details class="settings-panel chapter">
          <summary><span class="chapter-no">03</span><span class="chapter-title">{{ auth.user?.trial ? '体验账号' : '账号与安全' }}</span><span class="chapter-hint">昵称、密码与恢复码</span></summary>
          <div class="chapter-body">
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
          </div>
        </details>
        <details v-if="accountArchiveAvailable && auth.user && !auth.user.trial" class="settings-panel chapter">
          <summary><span class="chapter-title">个人资料</span></summary>
          <div class="chapter-body">
            <button class="quiet-button" type="button" @click="importOpen = true">导入个人资料</button>
          </div>
        </details>
        <details class="settings-panel chapter">
          <summary><span class="chapter-no">04</span><span class="chapter-title">会话</span><span class="chapter-hint">{{ auth.user?.trial ? '体验数据只属于本次会话' : '离开设备前记得退出' }}</span></summary>
          <div class="chapter-body">
            <div class="security-row">
              <div><h3>{{ auth.user?.trial ? '本次体验' : '当前登录' }}</h3>
                <p>{{ auth.user?.trial ? '退出或长时间无操作后，系统会清除本次体验数据。' : '退出后需重新输入密码才能进入。' }}</p></div>
              <ElButton :loading="exiting" class="exit-action" @click="exitSession">{{ auth.user?.trial ? '退出体验' : '退出登录' }}</ElButton>
            </div>
              <template v-if="auth.user && !auth.user.trial && accountArchiveAvailable">
                <button class="quiet-button" type="button" :aria-expanded="showDevices" @click="showDevices = !showDevices">
                  {{ showDevices ? '收起登录设备' : '查看登录设备' }}
                </button>
                <DeviceSessions v-if="showDevices" />
              </template>
          </div>
        </details>
      </div>
    </div>
    <ArchiveImportDialog v-if="importOpen && auth.user && !auth.user.trial" @close="importOpen = false" />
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
/* 偏好册：左活体样张＋右可收起章节 */
.settings-layout { display:grid; grid-template-columns:300px minmax(0,1fr); gap:18px; align-items:start; scrollbar-gutter:auto; }
.preview-rail { position:sticky; top:12px; display:flex; flex-direction:column; gap:10px; }
.preview-page { padding:16px; border:1px solid var(--line); border-radius:16px; background:var(--surface); box-shadow:var(--shadow-card, 0 10px 30px rgba(0,0,0,.06)); }
.preview-scene { position:relative; display:block; height:96px; margin-bottom:12px; border-radius:10px; overflow:hidden; background:var(--bg-soft); }
.preview-eyebrow { margin:0 0 6px; color:var(--warm); font:600 9px/1.5 var(--font-sans); letter-spacing:.17em; }
.preview-page h2 { margin:0 0 8px; font:600 20px/1.35 var(--font-serif); letter-spacing:-.02em; }
.preview-body { margin:0; color:var(--ink-2); font:400 var(--reading-font-size)/1.85 var(--font-sans); }
.preview-meta { margin:10px 0 0; color:var(--muted); font:400 12px/1.5 var(--font-sans); }
.preview-hint { margin:0; color:var(--muted); font:400 12px/1.6 var(--font-sans); }
.settings-chapters { display:flex; flex-direction:column; gap:14px; min-width:0; }
.settings-panel { padding:clamp(16px,2vw,24px); border:1px solid var(--line); border-radius:16px; background:var(--surface); }
.chapter > summary { display:flex; align-items:baseline; gap:10px; flex-wrap:wrap; cursor:pointer; list-style:none; padding-bottom:10px; border-bottom:1px solid var(--line); }
.chapter > summary::-webkit-details-marker { display:none; }
.chapter > summary:focus-visible { outline:2px solid var(--accent); outline-offset:4px; border-radius:6px; }
.chapter-no { color:var(--muted); font:500 12px/1 var(--font-numeral); letter-spacing:.12em; }
.chapter-title { font:600 20px/1.4 var(--font-serif); letter-spacing:-.02em; }
.chapter-hint { margin-left:auto; color:var(--muted); font:400 12px/1.5 var(--font-sans); }
.chapter-body { padding-top:14px; }
.chapter:not([open]) > summary { border-bottom:0; padding-bottom:0; }
.panel-hint { margin:0 0 16px; color:var(--muted); font:400 13px/1.6 var(--font-sans); }
@media (max-width: 900px) {
  .settings-layout { grid-template-columns:1fr; }
  .preview-rail { position:static; }
  .preview-scene { height:72px; }
}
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
@media (min-width:600px) { .chapter-body :deep(.scene-picker) { grid-template-columns:repeat(4,minmax(0,1fr)); } }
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
