<script setup lang="ts">
import { Download, EditPen, Lock, Monitor, Upload, Warning } from '@element-plus/icons-vue'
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
import { mockApiEnabled } from '@/shared/api/config'
import { useAuthStore } from '@/stores/auth'
import { authApi } from '@/modules/auth/api/auth.api'
import AppDialog from '@/shared/components/AppDialog.vue'
import ArchiveImportDialog from '@/modules/data-management/ArchiveImportDialog.vue'
import DeviceSessions from '@/modules/settings/components/DeviceSessions.vue'
import { accountArchiveAvailable } from '@/modules/data-management/api/data.api'
import AccountAvatar from '@/shared/components/AccountAvatar.vue'
import AppearanceFields from '@/shared/components/AppearanceFields.vue'
import { readingLight, readingLights, setReadingLight } from '@/shared/composables/useReadingLight'
import { useTheme } from '@/shared/composables/useTheme'
import SceneMotionSwitch from '@/modules/timeline/components/scenery/SceneMotionSwitch.vue'
import TimelineScenePicker from '@/modules/timeline/components/TimelineScenePicker.vue'
import RecordKind from '@/shared/components/RecordKind.vue'
import samplePhoto from '@/assets/reading-sample.webp'
import { PATHS } from '@/shared/constants/paths'
import { timestampDate } from '@/shared/utils/date'
import CoverSettings from '@/modules/yearbook/components/CoverSettings.vue'
import ReadingModes from '../components/ReadingModes.vue'
import ReadingPreferences from '../components/ReadingPreferences.vue'
import RecoveryCodeSetting from '../components/RecoveryCodeSetting.vue'

const auth = useAuthStore()
const chapter = ref('appearance')
const preference = ref<'paper' | 'reading' | 'opening'>('paper')
const preferenceGroups = { paper: '纸张与色调', reading: '阅读', opening: '开卷' } as const
const sections = computed(() => [
  { id: 'appearance', title: '装帧与阅读' },
  { id: 'scene', title: '长卷风景' },
  { id: 'account', title: auth.user?.trial ? '本次体验' : '账号与安全' },
  ...(accountArchiveAvailable && auth.user && !auth.user.trial ? [{ id: 'archive', title: '个人资料' }] : []),
  ...(!auth.user?.trial ? [{ id: 'sessions', title: '登录设备' }] : []),
])
const papers = { grain: '书纸', plain: '平滑', linen: '亚麻', velvet: '丝绒', xuan: '宣纸' } as const
const importOpen = ref(false)
const router = useRouter()
const { exitSession, exiting } = useSessionExit()
const { night, setNight, paper, setPaper } = useTheme()
const nightOptions = [
  { value: 'plum', label: '墨紫' },
  { value: 'warm', label: '暖棕' },
  { value: 'neutral', label: '中性' },
] as const

const createdAt = computed(() => (auth.user ? timestampDate(auth.user.createdAt) : ''))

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
  changing.value = true
  const generation = auth.generation
  try {
    const valid = await pwdFormRef.value?.validate().catch(() => false)
    if (!valid || auth.generation !== generation) return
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

const deleting = ref(false)
async function deleteAccount() {
  if (deleting.value || !auth.user || auth.user.trial) return
  const generation = auth.generation
  deleting.value = true
  try {
    await ElMessageBox.confirm('注销会永久删除全部记录、照片和最近删除中的内容。请先确认需要的资料已备份。', '注销账号', {
      type: 'warning',
      confirmButtonText: '继续注销',
      confirmButtonClass: 'danger-outline',
      cancelButtonText: '取消',
    })
    if (generation !== auth.generation) return
    const { value } = await ElMessageBox.prompt('注销后无法找回原有记录和照片。请输入当前密码确认。', '最后确认', {
      type: 'error',
      inputType: 'password',
      inputPlaceholder: '当前密码',
      inputValidator: password => !!password || '请输入当前密码',
      confirmButtonText: '确认注销账号',
      confirmButtonClass: 'danger-confirm',
      cancelButtonText: '取消',
    })
    if (generation !== auth.generation) return
    await authApi.deleteAccount(value)
    ElMessage.success('账号已注销')
    await clearSession()
    await router.replace(PATHS.login)
  } catch {
    // 取消不请求；请求失败由拦截器提示，不自动重试注销。
  } finally {
    deleting.value = false
  }
}
</script>

<template>
  <section class="app-page account-page scroll-page">
    <header class="workspace-heading">
      <h1>年鉴装帧与个人设置</h1>
      <nav aria-label="设置栏目">
        <button v-for="section in sections" :key="section.id" type="button" :aria-pressed="chapter === section.id"
          @click="chapter = section.id">{{ section.title }}</button>
      </nav>
    </header>
    <AppDialog :visible="editingName" :busy="savingName" :icon="EditPen" title="修改昵称" width="380px" @close="editingName = false">
      <form @submit.prevent="saveNickname">
        <label>昵称<ElInput v-model="nickname" maxlength="64" show-word-limit autofocus :disabled="savingName" /></label>
        <p v-if="!auth.user?.trial" class="panel-hint">修改昵称不会改变登录用户名。</p>
        <div class="dialog-actions"><ElButton :disabled="savingName" @click="editingName = false">取消</ElButton>
          <ElButton type="primary" native-type="submit" :loading="savingName" :disabled="!nickname.trim()">保存昵称</ElButton></div>
      </form>
    </AppDialog>
    <div class="settings-layout scroll-content" :class="{ single: chapter !== 'appearance' }" role="region" tabindex="0" aria-label="设置内容">
      <aside v-if="chapter === 'appearance'" class="preview-rail" aria-label="当前外观样张">
        <div class="preview-page book-paper" :data-light="readingLight">
          <p class="preview-eyebrow">阅读样张</p>
          <h2>校门外还有一段路</h2>
          <p class="preview-body">交完钥匙和校园卡，柜门还是开着。我又上楼去关了一下。周航下午还要去学院，说以后回来再吃二食堂。</p>
          <img class="preview-scene" :src="samplePhoto" alt="">
          <p class="preview-meta">2026 年 6 月 24 日　<RecordKind type="diary" /></p>
        </div>
      </aside>
      <div class="settings-chapters">
        <section v-show="chapter === 'appearance'" class="settings-panel" aria-label="装帧与阅读">
          <div class="chapter-body preferences">
            <div class="preference-tabs" role="group" aria-label="阅读设置分组">
              <button v-for="(label, key) in preferenceGroups" :key="key" type="button"
                :aria-pressed="preference === key" @click="preference = key">{{ label }}</button>
            </div>
            <div v-show="preference === 'paper'">
              <AppearanceFields show-theme-label part="theme" />
              <div class="pref-row">
                <h3>书页质感</h3>
                <fieldset class="night-options materials" aria-label="书页质感">
                  <label v-for="(label, key) in papers" :key="key">
                    <input type="radio" name="paper-feel" :value="key" :checked="paper === key" @change="setPaper(key)">
                    <span><i class="texture-sample" :class="key" aria-hidden="true" />{{ label }}</span>
                  </label>
                </fieldset>
              </div>
              <div class="pref-row">
                <h3>深色色调</h3>
                <fieldset class="night-options" aria-label="深色色调">
                  <label v-for="option in nightOptions" :key="option.value">
                    <input type="radio" name="night-tint" :value="option.value" :checked="night === option.value" @change="setNight(option.value)">
                    <span>{{ option.label }}</span>
                  </label>
                </fieldset>
              </div>
            </div>
            <ReadingModes v-show="preference === 'reading'" />
            <ReadingPreferences v-show="preference !== 'paper'" :opening="preference === 'opening'" />
            <div v-show="preference === 'reading'">
              <div class="pref-row">
                <h3>页边光影</h3>
                <fieldset class="night-options" aria-label="页边光影">
                  <label v-for="(label, key) in readingLights" :key="key">
                    <input type="radio" name="reading-light" :checked="readingLight === key" @change="setReadingLight(key)">
                    <span>{{ label }}</span>
                  </label>
                </fieldset>
              </div>
              <AppearanceFields part="motion" />
            </div>
            <div v-show="preference === 'opening'"><CoverSettings /></div>
          </div>
        </section>
        <section v-show="chapter === 'scene'" class="settings-panel" aria-label="长卷风景">
          <div class="chapter-body">
            <SceneMotionSwitch class="background-motion" />
            <TimelineScenePicker v-if="chapter === 'scene'" />
          </div>
        </section>
        <section v-show="chapter === 'account'" class="settings-panel" :aria-label="auth.user?.trial ? '本次体验' : '账号与安全'">
          <div class="chapter-body">
            <div class="identity">
              <AccountAvatar class="profile-avatar" />
              <div><strong>{{ auth.displayName }}</strong>
                <p v-if="auth.user?.trial">昵称仅用于本次体验。</p>
                <p v-else><span>用户名 {{ auth.user?.username }}</span><span v-if="createdAt">注册于 {{ createdAt }}</span></p>
              </div>
              <button type="button" class="workspace-action edit-name" @click="openNicknameEditor">修改昵称</button>
            </div>
            <div v-if="auth.user?.trial" class="security-row">
              <Monitor class="setting-icon" aria-hidden="true" />
              <div><h3>体验数据</h3><p>退出或长时间无操作后，系统会清除本次体验数据和草稿。</p></div>
              <ElButton :loading="exiting" class="exit-action" @click="exitSession">退出体验</ElButton>
            </div>
            <div v-else class="security-row">
              <Lock class="setting-icon" aria-hidden="true" />
              <div><h3>登录密码</h3><p>更改后需重新登录。</p></div>
              <button type="button" class="workspace-action" @click="passwordOpen = true">修改密码</button>
            </div>
            <RecoveryCodeSetting v-if="!auth.user?.trial" class="security-row" />
            <div v-if="!auth.user?.trial" class="security-row danger-zone">
              <Warning class="setting-icon" aria-hidden="true" />
              <div><h3>注销账号</h3><p>永久删除账号、记录和照片。如需保留，请先<RouterLink :to="{ query: { dialog: 'export' } }">导出记录</RouterLink>。</p></div>
              <button type="button" class="delete-action" aria-label="注销账号" :disabled="deleting" @click="deleteAccount">注销</button>
            </div>
          </div>
        </section>
        <section v-if="accountArchiveAvailable && auth.user && !auth.user.trial" v-show="chapter === 'archive'" class="settings-panel" aria-label="个人资料">
          <div class="chapter-body">
            <div class="security-row">
              <Download class="setting-icon" aria-hidden="true" />
              <div><h3>导出记录</h3><p>选择部分文字，或备份包含原图的完整 ZIP。</p></div>
              <RouterLink class="quiet-button" :to="{ query: { dialog: 'export' } }">导出记录</RouterLink>
            </div>
            <div class="security-row">
              <Upload class="setting-icon" aria-hidden="true" />
              <div><h3>导入个人资料</h3><p>选择 MyLife 备份，核对记录后再确认导入。</p></div>
              <button class="quiet-button" type="button" @click="importOpen = true">选择备份</button>
            </div>
          </div>
        </section>
        <section v-if="!auth.user?.trial" v-show="chapter === 'sessions'" class="settings-panel" aria-label="登录设备">
          <div class="chapter-body">
            <div class="security-row">
              <Monitor class="setting-icon" aria-hidden="true" />
              <div><h3>当前登录</h3>
                <p>退出后需重新输入密码才能进入。</p></div>
              <ElButton :loading="exiting" class="exit-action" @click="exitSession">退出登录</ElButton>
            </div>
              <template v-if="auth.user && !auth.user.trial && !mockApiEnabled">
                <DeviceSessions v-if="chapter === 'sessions'" />
              </template>
          </div>
        </section>
      </div>
    </div>
    <ArchiveImportDialog v-if="importOpen && auth.user && !auth.user.trial" @close="importOpen = false" />
    <AppDialog :visible="passwordOpen" :busy="changing" :icon="Lock" title="修改密码" width="420px" @close="closePassword">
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
.preference-tabs { display:flex; gap:4px; padding:4px; background:var(--bg); border-radius:14px; margin-bottom:24px; }
.preference-tabs button { flex:1; padding:6px; font:var(--type-meta); border:0; border-radius:10px; background:none; color:var(--ink-2); min-height:44px; }
.preference-tabs button[aria-pressed=true] { background:var(--surface-raised); color:var(--accent-deep); box-shadow:var(--shadow-card); }
.preferences .pref-row { display:grid; grid-template-columns:minmax(0,1fr); justify-items:stretch; gap:12px; padding-block:18px 4px; margin-top:18px; }
.preferences .pref-row .night-options { display:grid; grid-template-columns:repeat(auto-fit,minmax(66px,1fr)); min-width:0; background:none; width:100%; border:0; gap:6px; padding:0; flex-wrap:wrap; }
.preferences .pref-row .night-options.materials { grid-template-columns:repeat(5,minmax(0,1fr)); }
.preferences .night-options label { min-width:0; }
.preferences .night-options span { padding-inline:4px; min-height:44px; justify-content:center; border:1px solid var(--line); border-radius:10px; }
.preferences .night-options :checked + span { border-color:var(--accent); }
.preferences .materials span { padding:10px 4px; }
.preferences .texture-sample { height:38px; width:82%; }
@media(min-width:901px) {
  .settings-layout:not(.single) .preview-rail { grid-area:1 / 2; top:0; }
  .settings-layout:not(.single) .settings-chapters { grid-area:1 / 1; }
  .preview-rail .preview-page { display:flex; flex-direction:column; padding-inline:10%; }
  .preview-page .preview-scene { margin:18px auto 0; width:auto; max-width:100%; object-fit:contain; height:auto; max-height:22dvh; }
  .preview-page .preview-meta { order:-1; margin:0 0 8px; }
  .preview-page .preview-eyebrow { order:2; align-self:center; margin:20px 0 0; }
  .preview-page h2 { border-bottom:1px solid var(--line); padding-bottom:12px; }
}
.preview-page[data-light=lamp] { --glow:radial-gradient(ellipse at 98% 0, rgb(245 178 88 / 15%), transparent 65%); }
.preview-page[data-light=window] { --glow:linear-gradient(120deg, rgb(180 215 255 / 17%),transparent 48%); }
.account-page { width:100%; max-width:1100px; margin-inline:auto; }
.workspace-heading { margin-bottom:18px; }
.workspace-heading h1 { font:600 clamp(27px,3vw,34px)/1.35 var(--font-serif); }

.settings-layout { display:grid; grid-template-columns:minmax(0, 1fr) minmax(0, 1.15fr); gap:26px; align-items:start; scrollbar-gutter:auto; }
.preview-rail { position:sticky; top:12px; display:flex; flex-direction:column; gap:10px; }
.preview-page { padding:clamp(18px,2.5vw,32px); border:1px solid var(--line); border-radius:var(--radius-card); background:var(--glow, linear-gradient(transparent,transparent)),var(--paper-background); box-shadow:var(--paper-shadow),var(--shadow-card); }
.preview-scene { position:relative; display:block; width:100%; height:clamp(130px,23vh,205px); object-fit:cover; margin-bottom:24px; border-radius:10px; overflow:hidden; background:var(--bg-soft); }
.preview-eyebrow { margin:0 0 6px; color:var(--warm); font:600 9px/1.5 var(--font-sans); letter-spacing:.17em; }
.preview-page h2 { margin:0 0 8px; font:600 20px/1.35 var(--font-serif); letter-spacing:-.02em; }
.preview-body { margin:0; color:var(--ink-2); font:400 var(--reading-font-size)/1.85 var(--font-sans); }
.preview-meta { margin:10px 0 0; color:var(--muted); font:400 12px/1.5 var(--font-sans); }
.preview-hint { margin:0; color:var(--muted); font:400 12px/1.6 var(--font-sans); }
.settings-chapters { display:flex; flex-direction:column; gap:14px; min-width:0; }
.settings-panel { padding:clamp(16px,2vw,24px); border:1px solid var(--line); border-radius:16px; background:var(--surface); }
.background-motion { margin-bottom: 10px; }
.panel-hint { margin:0 0 16px; color:var(--muted); font:400 13px/1.6 var(--font-sans); }
@media (max-width: 900px) {
  .settings-layout { grid-template-columns:1fr; }
  .preview-rail { position:static; }
  .preview-scene { height:132px; }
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
@media (min-width:600px) {
  .chapter-body :deep(.scene-picker) { grid-template-columns:repeat(3,minmax(0,1fr)); }
  .chapter-body :deep(.scene-picker .panorama) { grid-column:auto; }
  .chapter-body :deep(.scene-picker .panorama .sample) { height:84px; }
}
.identity { display:flex; align-items:center; gap:16px; margin:0 0 12px; padding:4px 0; overflow-wrap:anywhere; }
.profile-avatar { --account-avatar-size: 44px; }
.identity strong { font:600 19px/1.4 var(--font-sans); }
.identity p,.security-row p { margin:4px 0 0; font:14px/1.5 var(--font-sans); color:var(--muted); }
.identity > div { flex:1 1 9rem; min-width:0; }
.identity p { display:flex; flex-wrap:wrap; gap:2px 14px; }
.security-row { display:flex; align-items:center; justify-content:space-between; flex-wrap:wrap; border-top: 1px solid var(--line); padding-block: 18px; gap: 14px; }
.security-row:first-child { border-top: none; }
.security-row :deep(.setting-icon) { width: 22px; color: var(--accent-deep); }
.security-row.danger-zone .setting-icon { color: var(--danger); }
.security-row > :deep(div) { flex: 1 1 135px; min-width: 0; }
.security-row :deep(:is(.workspace-action, .quiet-button)), .edit-name {
  border: 1px solid var(--line);
  border-radius: 999px;
  padding: 9px 16px;
  min-height: 40px;
}
.security-row h3 { font:500 15px/1.4 var(--font-sans); }
.delete-action { color:var(--danger); border:1px solid color-mix(in srgb,var(--danger) 50%,var(--line)); border-radius:8px; background:transparent; padding:8px 12px; cursor:pointer; }
.dialog-actions { display:flex; justify-content:flex-end; }
.edit-name { margin-left:auto; } .identity { flex-wrap:wrap; } .dialog-actions { margin-top:14px; }
.workspace-heading { flex-wrap:wrap; gap:12px; }
.workspace-heading nav { display:flex; flex-wrap:wrap; gap:4px 20px; }
.workspace-heading nav button {
  padding:0; border:none; border-bottom:2px solid transparent; color:var(--muted);
  background:none; min-height:42px; font:500 14px var(--font-sans);
}
.workspace-heading nav [aria-pressed=true] { border-color:var(--accent); color:var(--accent-deep); font-weight:650; }
.settings-layout.single { display:block; max-width:890px; width:100%; margin-inline:auto; }
.settings-panel { border-radius:var(--radius-card); box-shadow:var(--shadow-card); }
.preview-eyebrow { font-size:12px; }
.preview-page h2 { font-size:clamp(21px,2.2vw,28px); margin:12px 0 18px; }
.preview-meta { display:flex; align-items:center; gap:10px; margin-top:24px; }
.materials { min-width:0; flex-wrap:wrap; }
.materials span { flex-direction:column; gap:5px; padding:6px 9px; }
.texture-sample { width:38px; height:22px; border-radius:5px; border:1px solid var(--line); }
@media(max-width:720px) {
  .settings-layout { gap:14px; }
  .security-row :deep(.setting-icon) { display: none; }
  .security-row { gap: 10px; }
  .preview-page {
    display: grid;
    grid-template-columns: 28% minmax(0, 1fr);
    gap: 5px 14px;
    align-items: center;
  }
  .preview-scene { grid-column:1; grid-row: 1 / 4; height: 100%; min-height: 88px; margin: 0; }
  .preview-eyebrow { margin: 0; }
  .preview-page h2 { margin: 0; font-size: 19px; }
  .preview-meta { grid-area: 3 / 2; margin: 0; flex-wrap: wrap; gap: 3px 6px; }
  .preview-body { grid-column: 1 / -1; margin-top: 8px; }
  .workspace-heading nav { gap:0 14px; }
  .workspace-heading nav button { font-size:13px; }
  .night-options[aria-label="页边光影"] { flex-wrap: wrap; }
  .night-options[aria-label="页边光影"] span { padding-inline: 9px; }
  .materials { width:100%; }
  .materials label { flex:1; }
  .materials span { padding-inline:3px; }
  .texture-sample { width: min(38px, 9vw); }
}
.danger-zone h3 { color:var(--danger); }
.danger-zone a { text-decoration:underline; }
</style>
