<script setup lang="ts">
import DateField from '@/shared/components/DateField.vue'
import { Flag } from '@element-plus/icons-vue'
/**
 * 人生阶段管理：阶段卡片列表 + 新建/编辑弹窗（起止日期/介绍/排序）+ 删除确认。
 * 开始日期晚于结束日期时进行前端校验报错。
 */
import { computed, onBeforeUnmount, onMounted, reactive, ref, watch } from 'vue'
import { ElButton, ElForm, ElFormItem, ElInput, ElInputNumber, ElMessage, ElMessageBox } from 'element-plus'
import type { FormInstance, FormRules } from 'element-plus'
import AttachmentPicker from '@/shared/components/AttachmentPicker.vue'
import AppDialog from '@/shared/components/AppDialog.vue'
import CollectionEmpty from '@/shared/components/CollectionEmpty.vue'
import AppImage from '@/shared/components/AppImage.vue'
import AppLoading from '@/shared/components/AppLoading.vue'
import { mediaThumbnailUrl } from '@/shared/utils/media'
import { usePreviewStore } from '@/stores/preview'
import { useTimelineStore } from '@/modules/timeline/stores/timeline'
import { lifeStageApi, type LifeStageSnapshot } from '../api/life-stage.api'
import { mergeStageFields } from '../mergeStageFields'
import type { LifeStage } from '@/shared/types/entities'
import { ApiError } from '@/shared/api/http'
import { useUnsavedGuard } from '@/shared/composables/useUnsavedGuard'
import { useAuthStore } from '@/stores/auth'

const preview = usePreviewStore()
const timeline = useTimelineStore()
const auth = useAuthStore()

const loading = ref(false)
const error = ref(false)
const list = ref<LifeStage[]>([])

const dialogOpen = ref(false)
const editId = ref<string | null>(null)
const original = ref<LifeStageSnapshot>()
const submitting = ref(false)
const cover = ref<string[]>([])
const uploadingCover = ref(false)
const createUncertain = ref(false)
const initialSnapshot = ref('')
const formRef = ref<FormInstance>()

const form = reactive({
  name: '',
  startDate: '',
  endDate: '',
  description: '',
  sortOrder: 1,
})

const snapshot = () => JSON.stringify({ ...form, cover: cover.value })
const dirty = computed(() => dialogOpen.value && snapshot() !== initialSnapshot.value)
useUnsavedGuard(() => auth.isLoggedIn && dialogOpen.value && (dirty.value || submitting.value || uploadingCover.value))
let active = true
const generation = auth.generation
const isCurrent = () => active && auth.generation === generation
onBeforeUnmount(() => {
  active = false
  if (preview.draft?.kind === 'stage') preview.discard()
})

const rules: FormRules = {
  name: [{ required: true, whitespace: true, message: '请输入阶段名称', trigger: 'blur' }],
  sortOrder: [{ required: true, type: 'integer', min: 1, max: 2147483647, message: '请输入有效的排序数字' }],
  startDate: [{ required: true, message: '请选择开始日期', trigger: 'change' }],
  endDate: [{
    validator: (_rule, end, done) => done(end && form.startDate > end ? new Error('结束日期须等于或晚于开始日期') : undefined),
    trigger: 'change',
  }],
}

async function loadLifeStages() {
  loading.value = true
  error.value = false
  try {
    list.value = await lifeStageApi.list()
  } catch {
    error.value = true
  } finally {
    loading.value = false
  }
}

function updateDraft() {
  if (!dirty.value) {
    if (preview.draft?.kind === 'stage') preview.discard()
    return
  }
  preview.setDraft({
    kind: 'stage',
    mode: editId.value ? 'edit' : 'create',
    id: editId.value ?? undefined,
    startDate: form.startDate,
    endDate: form.endDate || null,
    title: form.name || undefined,
  })
}

watch([dirty, () => form.startDate, () => form.endDate, () => form.name], updateDraft)

function startEditing() {
  createUncertain.value = false
  initialSnapshot.value = snapshot()
  dialogOpen.value = true
}

function openCreate() {
  editId.value = null
  original.value = undefined
  cover.value = []
  form.name = ''
  form.startDate = ''
  form.endDate = ''
  form.description = ''
  const highest = list.value.reduce((max, stage) => Math.max(max, stage.sortOrder), 0)
  form.sortOrder = Math.min(highest + 1, 2147483647)
  startEditing()
}

function applyStageFields(s: LifeStageSnapshot) {
  cover.value = s.coverMediaId ? [s.coverMediaId] : []
  form.name = s.name
  form.startDate = s.startDate
  form.endDate = s.endDate ?? ''
  form.description = s.description ?? ''
  form.sortOrder = s.sortOrder
}

function openEdit(s: LifeStage) {
  editId.value = s.id
  original.value = {
    name: s.name, startDate: s.startDate, endDate: s.endDate ?? null, description: s.description ?? null,
    coverMediaId: s.coverMediaId ?? null, sortOrder: s.sortOrder,
  }
  applyStageFields(original.value)
  startEditing()
}

async function reviewStageConflict(id: string, local: LifeStageSnapshot) {
  const base = original.value
  if (!base) return
  const latest = await lifeStageApi.get(id).catch(() => null)
  if (!latest || !isCurrent() || !dialogOpen.value || editId.value !== id) return
  const { fields, conflicts } = mergeStageFields(base, local, latest)
  const changes = conflicts.length ? '两边同时改过的字段，另一处保存的是：' + conflicts.join('；') + '。' : ''
  try {
    await ElMessageBox.confirm(changes + '保留你改过的字段，其余使用最新值。核对表单并再次保存才会写入。', '阶段已有更新', {
      confirmButtonText: '合并到表单', cancelButtonText: '暂不合并',
    })
  } catch { return }
  if (!isCurrent() || !dialogOpen.value || editId.value !== id) return
  openEdit(latest)
  applyStageFields(fields)
}

function closeDialog() {
  if (submitting.value || uploadingCover.value) return
  preview.discard()
  dialogOpen.value = false
  if (createUncertain.value) void loadLifeStages()
}

async function confirmCloseDialog(done = closeDialog) {
  if (submitting.value || uploadingCover.value) return
  if (dirty.value && !createUncertain.value) {
    try {
      await ElMessageBox.confirm('放弃这次尚未保存的阶段修改？', '关闭阶段编辑', {
        confirmButtonText: '放弃修改', cancelButtonText: '继续编辑', type: 'warning',
      })
    } catch { return }
  }
  done()
}

async function saveLifeStage() {
  if (submitting.value || uploadingCover.value || createUncertain.value) return
  const valid = await formRef.value?.validate().catch(() => false)
  if (!valid || submitting.value || uploadingCover.value || !dialogOpen.value || !isCurrent()) return
  const payload: LifeStageSnapshot = {
    name: form.name,
    startDate: form.startDate,
    endDate: form.endDate || null,
    description: form.description || null,
    sortOrder: form.sortOrder,
    coverMediaId: cover.value[0] ?? null,
  }
  submitting.value = true
  preview.markSaving()
  try {
    if (editId.value) {
      if (!original.value) throw new Error('缺少阶段原值')
      await lifeStageApi.update(editId.value, { ...payload, expected: original.value })
    } else await lifeStageApi.create(payload)
    if (!isCurrent()) return
    preview.commit()
    timeline.invalidateTimelineData()
    ElMessage.success(editId.value ? '已保存' : '已创建')
    dialogOpen.value = false
    loadLifeStages()
  } catch (cause) {
    if (!isCurrent()) return
    preview.saving = false
    if (cause instanceof ApiError && cause.code === 40901) {
      void loadLifeStages()
      if (editId.value) await reviewStageConflict(editId.value, payload)
    }
    createUncertain.value = !editId.value && cause instanceof ApiError && cause.writeUncertain
  } finally {
    submitting.value = false
  }
}

async function removeStage(s: LifeStage) {
  try {
    await ElMessageBox.confirm(`确定删除阶段「${s.name}」吗？其下的日记、学习记录和事件将保留。`, '删除阶段', {
      type: 'warning',
      confirmButtonText: '删除阶段',
      confirmButtonClass: 'danger-confirm',
      cancelButtonText: '取消',
    })
  } catch {
    return
  }
  try {
    await lifeStageApi.remove(s.id)
    ElMessage.success('已删除')
    loadLifeStages()
  } catch {
    /* 错误提示由 http 拦截器统一处理 */
  }
}

function formatStageDateRange(s: LifeStage): string {
  return s.endDate ? `${s.startDate} ~ ${s.endDate}` : `${s.startDate} ~ 至今`
}

onMounted(loadLifeStages)
</script>

<template>
  <div class="list-page scroll-page">
    <header class="page-head">
      <div>
        <h1 class="page-title">人生阶段</h1>
        <p v-if="list.length" class="page-sub">共 {{ list.length }} 个阶段</p>
      </div>
      <ElButton v-if="list.length || error" type="primary" @click="openCreate">新建阶段</ElButton>
    </header>

    <AppLoading v-if="loading" text="正在加载阶段…" />
    <div v-else-if="error" class="state-error" role="status">
      <p>加载失败，请稍后重试</p>
      <ElButton @click="loadLifeStages">重试</ElButton>
    </div>
    <CollectionEmpty v-else-if="!list.length" illustration="flag" title="给一段时光起个名字"
      description="比如大学四年，或来到新城市的第一年。" action="新建阶段" @action="openCreate" />
    <div v-else class="stage-grid scroll-content" tabindex="0" aria-label="人生阶段">
      <article v-for="s in list" :key="s.id" class="stage-card">
        <AppImage
          v-if="s.coverMediaId"
          class="card-cover"
          :src="mediaThumbnailUrl(s.coverMediaId, 'small')"
          :alt="`${s.name}的封面`"
          ratio="16 / 9"
        />
        <p class="card-meta">
          <span class="card-range">{{ formatStageDateRange(s) }}</span>
        </p>
        <div class="card-head">
          <h2 class="card-title">{{ s.name }}</h2>
          <span class="card-actions">
            <button
              type="button"
              class="card-action"
              :aria-label="`编辑阶段「${s.name}」`"
              title="编辑"
              @click="openEdit(s)"
            >
              <svg
                width="16" height="16" viewBox="0 0 24 24" fill="none" stroke="currentColor"
                stroke-width="1.6" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"
              >
                <path d="M12 20h9" />
                <path d="M16.5 3.5a2.121 2.121 0 0 1 3 3L7 19l-4 1 1-4L16.5 3.5z" />
              </svg>
            </button>
            <button
              type="button"
              class="card-action danger"
              :aria-label="`删除阶段「${s.name}」`"
              title="删除"
              @click="removeStage(s)"
            >
              <svg
                width="16" height="16" viewBox="0 0 24 24" fill="none" stroke="currentColor"
                stroke-width="1.6" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"
              >
                <path d="M3 6h18" />
                <path d="M19 6v14a2 2 0 0 1-2 2H7a2 2 0 0 1-2-2V6" />
                <path d="M8 6V4a2 2 0 0 1 2-2h4a2 2 0 0 1 2 2v2" />
                <path d="M10 11v6M14 11v6" />
              </svg>
            </button>
          </span>
        </div>
        <p v-if="s.description" class="card-desc">{{ s.description }}</p>
      </article>
    </div>

    <AppDialog :icon="Flag" :visible="dialogOpen" :busy="submitting || uploadingCover" :before-close="confirmCloseDialog" :title="editId ? '编辑阶段' : '新建阶段'" width="520px" @close="closeDialog">
      <p v-if="createUncertain" role="alert">保存结果待确认，请先核对阶段列表。</p>
      <ElForm ref="formRef" :model="form" :rules="rules" label-position="top" :disabled="submitting || createUncertain">
        <ElFormItem label="阶段名称" prop="name">
          <ElInput v-model="form.name" placeholder="给这段时光起个名字" maxlength="40" />
        </ElFormItem>
        <div class="date-range-row">
          <ElFormItem label="开始日期" prop="startDate">
            <DateField v-model="form.startDate" label="开始日期" required :max="form.endDate"
              :disabled="submitting || createUncertain" @update:model-value="formRef?.clearValidate('startDate')" />
          </ElFormItem>
          <ElFormItem label="结束日期（可选）" prop="endDate">
            <DateField v-model="form.endDate" label="结束日期" placeholder="仍在进行可留空" :min="form.startDate"
              :disabled="submitting || createUncertain" @update:model-value="formRef?.clearValidate('endDate')" />
          </ElFormItem>
        </div>
        <p class="range-note">结束日期留空表示这段经历仍在继续。</p>
        <ElFormItem label="介绍">
          <ElInput v-model="form.description" type="textarea" :rows="3" maxlength="10000" placeholder="写写这段时间的经历（可选）" />
        </ElFormItem>
        <ElFormItem label="阶段封面（可选）" class="stage-cover">
          <AttachmentPicker v-model="cover" ratio="16 / 9" :limit="1" :disabled="submitting || createUncertain" @uploading="uploadingCover = $event" />
        </ElFormItem>
        <ElFormItem label="排序" prop="sortOrder">
          <ElInputNumber v-model="form.sortOrder" :min="1" :max="2147483647" :step="1" step-strictly />
        </ElFormItem>
      </ElForm>
      <template #footer>
        <ElButton :disabled="submitting || uploadingCover" @click="confirmCloseDialog()">{{ createUncertain ? '返回列表核对' : '取消' }}</ElButton>
        <ElButton type="primary" :loading="submitting" :disabled="uploadingCover || createUncertain" @click="saveLifeStage">保存阶段</ElButton>
      </template>
    </AppDialog>
  </div>
</template>

<style scoped>
.page-head {
  display: flex;
  justify-content: space-between;
  align-items: flex-end;
  gap: 12px;
  flex-wrap: wrap;
}
.page-title {
  font: 600 clamp(24px, 3vw, 32px)/1.4 var(--font-serif);
}
.page-sub {
  margin-top: 4px;
  color: var(--muted);
  font-size: 12.5px;
}
.state-error {
  padding: 48px 16px;
  text-align: center;
  color: var(--muted);
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 12px;
}
.stage-grid {
  display: grid;
  grid-template-columns: repeat(auto-fill, minmax(min(100%, 298px), 1fr));
  gap: 22px;
  align-content: start;
  margin-top: 18px;
}
.stage-card {
  display: flex;
  flex-direction: column;
  gap: 8px;
  overflow: hidden;
  padding-bottom: 20px;
  border: 1px solid var(--line);
  border-radius: 22px;
  background: var(--surface);
  box-shadow: var(--shadow-card);
}
.card-cover { border-radius: 0; }
.card-meta, .card-head, .card-desc { margin-inline: 18px; }
.card-meta { margin-top: 18px; }
.card-head {
  display: flex;
  justify-content: space-between;
  align-items: flex-start;
  gap: 8px;
}
.card-title {
  flex: 1;
  min-width: 0;
  overflow-wrap: anywhere;
  font: 600 22px/1.5 var(--font-serif);
  color: var(--ink);
}
.card-actions {
  flex: none;
  display: inline-flex;
  gap: 2px;
  opacity: .78;
  transition: opacity var(--dur) ease;
}
.stage-card:hover .card-actions,
.stage-card:focus-within .card-actions {
  opacity: 1;
}
.card-action {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  min-width: 40px;
  min-height: 40px;
  border: none;
  border-radius: 10px;
  background: transparent;
  color: var(--muted);
  cursor: pointer;
  transition: color var(--dur) ease, background-color var(--dur) ease;
}
.card-action:hover {
  color: var(--accent-deep);
  background: var(--accent-soft);
}
.card-action.danger {
  color: var(--danger);
}
.card-action.danger:hover {
  color: var(--danger);
  background: color-mix(in srgb, var(--danger) 12%, transparent);
}
.card-meta {
  display: flex;
  align-items: baseline;
  gap: 8px;
  color: var(--muted);
}
.card-range {
  font: var(--type-meta);
  color: var(--warm);
}
.card-desc {
  overflow-wrap: anywhere;
  font: 400 15px/1.8 var(--font-sans);
  color: var(--ink-2);
}
@media (hover: none), (pointer: coarse) {
  .card-actions {
    opacity: 1;
  }
  .card-action {
    min-width: 44px;
    min-height: 44px;
  }
}
.date-range-row {
  display:grid;
  grid-template-columns:repeat(2,minmax(0,1fr));
  column-gap:14px;
}
@media(max-width:480px) {
  .date-range-row { grid-template-columns:1fr; }
}
.range-note { font: var(--type-meta); color: var(--muted); margin: 0 0 16px; }
.stage-cover :deep(.attached-grid) { grid-template-columns: minmax(0, 320px); }
</style>
