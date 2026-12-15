<script setup lang="ts">
/**
 * 登录页：进入 MyLife 的门。
 */
import { computed, nextTick, onMounted, reactive, ref } from 'vue'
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
const trialTemplates = ref<TrialTemplates['templates']>([])
// 访客可以直接从空的账号输入框切换到体验，不应在经过时触发必填提示。
const loginAttempted = ref(false)
const validateOnBlur = computed(() => loginAttempted.value || !trialTemplates.value.length)
const selectedTemplate = ref<string | null>(null)
const startingTrial = ref(false)
const trialOpen = ref(false)
const trialTrigger = ref<HTMLButtonElement>()
const trialTitle = ref<HTMLHeadingElement>()
const singleTemplate = computed(() => trialTemplates.value.length === 1 ? trialTemplates.value[0] : null)
const trialOptions = computed(() => [...trialTemplates.value, { key: '', name: '随机选择' }])

async function openTrial() {
  if (submitting.value || startingTrial.value) return
  trialOpen.value = true
  await nextTick()
  trialTitle.value?.focus()
}

async function closeTrial() {
  if (startingTrial.value) return
  trialOpen.value = false
  await nextTick()
  trialTrigger.value?.focus()
}

onMounted(() => {
  void authApi.registrationStatus().then(status => {
    registrationOpen.value = status.enabled
  }).catch(() => { registrationOpen.value = false })
  void authApi.trialTemplates().then(status => {
    if (!status.enabled) return
    trialTemplates.value = status.templates
    selectedTemplate.value = status.templates[0]?.key ?? null
  }).catch(() => { trialTemplates.value = [] })
})

const rules: FormRules = {
  username: [{ required: true, message: '请输入用户名', trigger: 'blur' }],
  password: [{ required: true, message: '请输入密码', trigger: 'blur' }],
}

async function submitLogin() {
  if (trialOpen.value || submitting.value || startingTrial.value) return
  loginAttempted.value = true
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
  if (!trialOpen.value || templateKey === null || submitting.value || startingTrial.value) return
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
  <AuthSpread title="登录" layout="login" :trial-open="trialOpen">
    <ElForm
      ref="formRef"
      :model="form"
      :rules="rules"
      label-position="top"
      hide-required-asterisk
      @submit.prevent="submitLogin"
    >
      <ElFormItem label="用户名" prop="username">
        <ElInput
          v-model="form.username" placeholder="请输入用户名"
          autocomplete="username"
          :validate-event="validateOnBlur"
          aria-required="true"
        />
      </ElFormItem>
      <ElFormItem label="密码" prop="password">
        <ElInput
          v-model="form.password" placeholder="请输入密码"
          type="password"
          show-password
          autocomplete="current-password"
          :validate-event="validateOnBlur"
          aria-required="true"
        />
      </ElFormItem>
      <ElButton class="submit-btn" native-type="submit" type="primary" :loading="submitting" :disabled="startingTrial">
        登录
      </ElButton>
    </ElForm>

    <button
      v-if="trialTemplates.length"
      ref="trialTrigger"
      type="button"
      class="trial-trigger"
      :disabled="submitting"
      @click="openTrial"
    >
      <svg
        class="trial-book" aria-hidden="true" width="20" height="20" viewBox="0 0 20 20"
        fill="none" stroke="currentColor" stroke-width="1.4" stroke-linejoin="round"
      >
        <path d="M2 4c3-1 5 0 8 2 3-2 5-3 8-2v11c-3-1-5 0-8 2-3-2-5-3-8-2Zm8 2v11" />
      </svg>
      <span>先翻翻示例年鉴</span>
      <span class="trial-hint">免注册</span>
    </button>

    <nav class="auth-links" aria-label="账号帮助">
      <RouterLink :to="{ path: PATHS.recoverPassword, query: { redirect: route.query.redirect } }">忘记密码？</RouterLink>
      <RouterLink v-if="registrationOpen" :to="{ path: PATHS.register, query: { redirect: route.query.redirect } }">创建账号</RouterLink>
    </nav>

    <template #trial>
      <form class="trial-entry" aria-labelledby="trial-title"
        @submit.prevent="submitTrial" @keydown.esc.stop.prevent="closeTrial"
      >
        <p class="trial-eyebrow">免注册体验</p>
        <h1 id="trial-title" ref="trialTitle" class="trial-title" tabindex="-1">
          {{ singleTemplate ? '翻开示例年鉴' : '选一本年鉴' }}
        </h1>
        <div v-if="singleTemplate" class="trial-feature">
          <span class="trial-cover" :class="{ 'is-college': singleTemplate.key === 'college-life' }" aria-hidden="true" />
          <div class="trial-copy">
            <strong class="trial-name">{{ singleTemplate.name }}</strong>
            <p class="trial-description">
              {{ singleTemplate.key === 'college-life'
                ? '从初入校园到毕业，翻看四年的日记、照片与重要时刻。'
                : '翻开这本年鉴，沿着时间线看看那些被记下的日子。' }}
            </p>
          </div>
        </div>
        <div v-else class="trial-options" role="radiogroup" aria-labelledby="trial-title">
          <label v-for="item in trialOptions" :key="item.key" class="trial-option">
            <input v-model="selectedTemplate" type="radio" name="trial-template" :value="item.key" :disabled="startingTrial" />
            <span class="trial-name">{{ item.name }}</span>
          </label>
        </div>
        <ElButton
          class="trial-submit"
          type="primary"
          native-type="submit"
          :loading="startingTrial"
          :disabled="selectedTemplate === null || submitting"
          aria-describedby="trial-lifetime"
        >
          开始体验
        </ElButton>
        <p id="trial-lifetime">退出或长时间无操作后，本次体验数据会被清除。</p>
        <button type="button" class="trial-back" :disabled="startingTrial" @click="closeTrial">
          <svg aria-hidden="true" width="16" height="16" viewBox="0 0 16 16" fill="none"
            stroke="currentColor" stroke-width="1.5" stroke-linecap="round" stroke-linejoin="round"
          >
            <path d="M6.5 3 1.5 8l5 5M2 8h12" />
          </svg>
          返回登录
        </button>
      </form>
    </template>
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

.submit-btn {
  font-size: 15px;
}

.trial-trigger {
  margin-top: 12px;
  position: relative;
  display: flex;
  align-items: center;
  justify-content: center;
  gap: 8px;
  min-height: 44px;
  padding: 9px 30px;
  border: 1px solid color-mix(in srgb, var(--accent) 74%, var(--surface));
  border-radius: 999px;
  background: color-mix(in srgb, var(--accent) 6%, transparent);
  color: var(--ink-2);
  font: 550 14px/1.5 var(--font-sans);
  cursor: pointer;
}

.trial-book { flex: none; color: var(--warm); }
.trial-hint {
  padding-inline-start: 9px;
  border-inline-start: 1px solid color-mix(in srgb, var(--line-strong) 60%, transparent);
  color: var(--muted);
  font: 450 13px/1.1 var(--font-sans);
  white-space: nowrap;
}

.trial-trigger::after {
  content: '';
  position: absolute;
  inset-inline-end: 18px;
  width: 7px;
  height: 7px;
  border: solid var(--muted);
  border-width: 0 1.5px 1.5px 0;
  transform: translateY(-2px) rotate(45deg);
}

@media (hover: hover) {
  .trial-trigger:hover {
    background: color-mix(in srgb, var(--accent) 10%, transparent);
    border-color: var(--accent);
  }
}

.trial-trigger:active {
  background: color-mix(in srgb, var(--accent) 12%, transparent);
}

@media (prefers-reduced-motion: no-preference) {
  :root:not(.reduce-motion) .trial-trigger {
    transition: background-color 180ms var(--ease), border-color 180ms var(--ease);
  }
  :root:not(.reduce-motion) .trial-book { transition: transform 180ms var(--ease); }
}

@media (hover: hover) and (prefers-reduced-motion: no-preference) {
  :root:not(.reduce-motion) .trial-trigger:hover .trial-book { transform: scaleX(1.12); }
}

.trial-entry {
  display: grid;
  grid-template-columns: minmax(0, 1fr);
  grid-template-rows: auto auto minmax(156px, 1fr) auto auto auto;
  min-width: 0;
  padding-bottom: 2px;
}

.trial-back {
  display: inline-flex;
  align-items: center;
  justify-self: center;
  gap: 7px;
  min-height: 44px;
  margin-top: 24px;
  padding: 0;
  border: 0;
  background: none;
  color: var(--muted);
  font-size: 14px;
}

.trial-back:hover { color: var(--ink); }
.trial-back:disabled, .trial-trigger:disabled { opacity: .65; cursor: wait; }

.trial-title {
  font: 600 clamp(30px, 2.6vw, 36px)/1.3 var(--font-serif);
  letter-spacing: -.04em;
}
.trial-title:focus { outline: none; }

.trial-feature {
  display: grid;
  grid-template-columns: min(34%, 112px) minmax(0, 1fr);
  align-items: center;
  gap: 7%;
  padding-block: 20px 24px;
}

.trial-cover {
  position: relative;
  aspect-ratio: 5 / 7;
  background: var(--bg) url('../assets/lake-journal-dusk.webp') 72% center / cover;
  border-radius: 4px 9px 9px 4px;
  box-shadow: inset 0 0 0 1px #fff3, 0 2px #e5dac8, 0 4px #7b6661, 0 11px 18px #21162d42;
}
.trial-cover.is-college { background-image: url('@/assets/reading-sample.webp'); background-position: center; }
.trial-cover::before {
  content: '';
  position: absolute;
  inset: 0;
  border-radius: inherit;
  background: linear-gradient(90deg, #21162d85, #ffffff36 4%, #1d183785 7%, transparent 10%);
}
.trial-cover::after {
  content: '';
  position: absolute;
  top: 0;
  right: 13%;
  width: 11%;
  height: 21%;
  background: #eab971;
  clip-path: polygon(0 0, 100% 0, 100% 100%, 50% 80%, 0 100%);
}

.trial-name { overflow-wrap: anywhere; }
.trial-feature .trial-name { font: 600 clamp(21px, 2vw, 25px)/1.4 var(--font-serif); }
.trial-description {
  margin-top: 10px;
  font-size: 14px;
  line-height: 1.85;
  color: var(--ink-2);
  text-wrap: balance;
}

.trial-options {
  contain: size;
  overflow-y: auto;
  margin-block: 16px 20px;
  scrollbar-width: thin;
}
.trial-option {
  display: flex;
  gap: 12px;
  align-items: center;
  min-height: 56px;
  padding: 10px 12px;
  border-radius: 12px;
  cursor: pointer;
  font-size: 15px;
}
.trial-option input { flex: none; width: 17px; height: 17px; margin: 0; accent-color: var(--accent); }
.trial-option:hover { background: color-mix(in srgb, var(--accent) 6%, transparent); }
.trial-option:has(:checked) { background: color-mix(in srgb, var(--accent) 12%, transparent); }
.trial-option:has(:focus-visible) { outline: 2px solid var(--accent); outline-offset: -2px; }

.trial-submit { width: 100%; min-height: 46px; font-size: 15px; }
#trial-lifetime {
  text-align: center;
  margin-top: 16px;
  color: var(--muted);
  font-size: 12px;
  line-height: 1.65;
  text-wrap: balance;
}

@media (max-width: 360px) {
  .trial-description { font-size: 13px; line-height: 1.7; }
}
</style>
