<script setup lang="ts">
import { Folder } from '@element-plus/icons-vue'
/**
 * 知识分类管理：树形展示 + 新建/重命名/删除。
 */
import { computed, onMounted, reactive, ref } from 'vue'
import { ElButton, ElForm, ElFormItem, ElInput, ElMessage, ElMessageBox, ElOption, ElSelect, ElTree } from 'element-plus'
import type { FormInstance, FormRules } from 'element-plus'
import { knowledgeApi } from '@/modules/knowledge/api/knowledge.api'
import { flatCategories } from '@/modules/knowledge/utils/category'
import AppDialog from '@/shared/components/AppDialog.vue'
import CollectionEmpty from '@/shared/components/CollectionEmpty.vue'
import AppLoading from '@/shared/components/AppLoading.vue'
import type { KnowledgeCategory } from '@/shared/types/entities'
import { ApiError } from '@/shared/api/http'

const loading = ref(true)
const loadFailed = ref(false)
const tree = ref<KnowledgeCategory[]>([])

const dialogVisible = ref(false)
const saving = ref(false)
const createUncertain = ref(false)
const dialogMode = ref<'create' | 'edit'>('create')
const editingId = ref<string | null>(null)
const formRef = ref<FormInstance>()
const form = reactive({ name: '', parentId: '', sortOrder: 0 })

const rules: FormRules = {
  name: [{ required: true, whitespace: true, message: '请输入分类名称', trigger: 'blur' }],
}

const treeProps = { label: 'name', children: 'children' }

const parentOptions = computed(() => {
  const exclude = dialogMode.value === 'edit' ? editingId.value : null
  return flatCategories(tree.value, exclude)
})

async function loadCategoryTree() {
  loading.value = true
  loadFailed.value = false
  try {
    tree.value = await knowledgeApi.getCategoryTree()
  } catch {
    loadFailed.value = true
  } finally {
    loading.value = false
  }
}
onMounted(loadCategoryTree)

function openCreate(parentId: string | null = null) {
  createUncertain.value = false
  dialogMode.value = 'create'
  editingId.value = null
  form.name = ''
  form.sortOrder = 0
  form.parentId = parentId ?? ''
  dialogVisible.value = true
}

function openEdit(category: KnowledgeCategory) {
  createUncertain.value = false
  dialogMode.value = 'edit'
  editingId.value = category.id
  form.name = category.name
  form.sortOrder = category.sortOrder
  form.parentId = category.parentId ?? ''
  dialogVisible.value = true
}

async function saveCategory() {
  if (saving.value || createUncertain.value) return
  const valid = await formRef.value?.validate().catch(() => false)
  if (!valid || saving.value) return
  saving.value = true
  try {
    const payload = { name: form.name.trim(), parentId: form.parentId || null, sortOrder: form.sortOrder }
    if (dialogMode.value === 'create') {
      await knowledgeApi.createCategory(payload)
    } else {
      await knowledgeApi.updateCategory(editingId.value!, payload)
    }
    ElMessage.success(dialogMode.value === 'create' ? '分类已创建' : '分类已更新')
    dialogVisible.value = false
    await loadCategoryTree()
  } catch (cause) {
    createUncertain.value = dialogMode.value === 'create' && cause instanceof ApiError && cause.writeUncertain
  } finally {
    saving.value = false
  }
}

function closeCategoryEditor() {
  dialogVisible.value = false
  if (createUncertain.value) void loadCategoryTree()
}

async function confirmCategoryDeletion(category: KnowledgeCategory) {
  try {
    await ElMessageBox.confirm(`确定删除分类「${category.name}」吗？`, '删除分类', {
      type: 'warning',
      confirmButtonText: '删除分类',
      confirmButtonClass: 'danger-confirm',
      cancelButtonText: '取消',
    })
  } catch {
    return
  }
  try {
    await knowledgeApi.deleteCategory(category.id)
    ElMessage.success('分类已删除')
    await loadCategoryTree()
  } catch {
    // 409 等业务错误已由拦截器提示
  }
}
</script>

<template>
  <section class="page scroll-page">
    <header class="page-head">
      <h1 class="page-title">知识分类</h1>
      <ElButton v-if="tree.length || loadFailed" type="primary" @click="openCreate()">新建根分类</ElButton>
    </header>

    <AppLoading v-if="loading" />
    <div v-else-if="loadFailed" class="state">
      <p role="alert">暂时无法读取分类</p>
      <ElButton class="state-btn" @click="loadCategoryTree">重试</ElButton>
    </div>
    <CollectionEmpty v-else-if="tree.length === 0" title="建立第一个分类"
      description="用「读书摘记」或「摄影」这样的主题整理笔记。" action="新建分类" @action="openCreate()" />
    <div v-else class="tree-scroll scroll-content" tabindex="0" aria-label="知识分类树">
      <ElTree
        class="category-tree"
        :data="tree"
        node-key="id"
        :props="treeProps"
        :indent="0"
        :expand-on-click-node="false"
        default-expand-all
      >
        <template #default="{ data }">
          <div class="tree-node">
            <button type="button" class="node-label" :title="data.name" @click="openEdit(data)">
              <Folder aria-hidden="true" />{{ data.name }}
            </button>
            <span v-if="data.children.length" class="node-meta">{{ data.children.length }} 个子分类</span>
            <span class="node-actions">
              <button
                type="button"
                class="node-action"
                :aria-label="`新建「${data.name}」的子分类`"
                title="新建子分类"
                @click="openCreate(data.id)"
              >
                <svg
                  width="16" height="16" viewBox="0 0 24 24" fill="none" stroke="currentColor"
                  stroke-width="1.6" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"
                >
                  <path d="M12 5v14M5 12h14" />
                </svg>
              </button>
              <button
                type="button"
                class="node-action"
                :aria-label="`编辑分类「${data.name}」`"
                title="编辑"
                @click="openEdit(data)"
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
                class="node-action danger"
                :aria-label="`删除分类「${data.name}」`"
                title="删除"
                @click="confirmCategoryDeletion(data)"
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
        </template>
      </ElTree>
    </div>

    <AppDialog
      :icon="Folder"
      :visible="dialogVisible"
      :busy="saving"
      :title="dialogMode === 'create' ? '新建分类' : '编辑分类'"
      @close="closeCategoryEditor"
    >
      <p v-if="createUncertain" role="alert">保存结果待确认，请先核对分类列表。</p>
      <ElForm ref="formRef" :model="form" :rules="rules" label-position="top" :disabled="saving || createUncertain" @submit.prevent="saveCategory">
        <ElFormItem label="分类名称" prop="name">
          <ElInput v-model="form.name" placeholder="例如，摄影构图" maxlength="100" show-word-limit />
        </ElFormItem>
        <ElFormItem label="上一级分类">
          <ElSelect v-model="form.parentId" :empty-values="[null, undefined]" placeholder="选择上一级分类">
            <ElOption label="无（顶级分类）" :value="''" />
            <ElOption v-for="opt in parentOptions" :key="opt.id" :label="`${'　'.repeat(opt.depth)}${opt.name}`" :value="opt.id" />
          </ElSelect>
        </ElFormItem>
      </ElForm>
      <template #footer>
        <ElButton :disabled="saving" @click="closeCategoryEditor">{{ createUncertain ? '返回列表核对' : '取消' }}</ElButton>
        <ElButton type="primary" :loading="saving" :disabled="createUncertain" @click="saveCategory">保存分类</ElButton>
      </template>
    </AppDialog>
  </section>
</template>

<style scoped>
.page {
  display: flex;
  flex-direction: column;
  gap: 16px;
}
.page-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
}
.page-title {
  font: 600 clamp(24px, 3vw, 32px)/1.4 var(--font-serif);
  color: var(--ink);
}
.tree-scroll {
  padding: 8px clamp(10px, 2vw, 24px);
  background: var(--surface);
  border-radius: var(--radius-card);
}
.category-tree {
  --el-tree-node-hover-bg-color: transparent;
  --el-tree-expand-icon-color: var(--muted);
  background: transparent;
}
.category-tree :deep(.el-tree-node__content) {
  height: auto;
  min-height: 48px;
  background: var(--surface);
  border-bottom: 1px solid var(--line);
  padding: 4px 8px 4px 2px;
  margin-bottom: 2px;
  transition: border-color var(--dur) ease;
}
.category-tree :deep(.el-tree-node__content:hover) {
  border-color: color-mix(in srgb, var(--accent) 42%, var(--line));
}
.category-tree :deep(.el-tree-node:focus > .el-tree-node__content) {
  border-color: var(--accent);
}
.category-tree :deep(.el-tree-node__children) {
  margin-left: 14px;
  border-left: 1px solid var(--line);
  padding-left: 12px;
}
.tree-node {
  flex: 1;
  min-width: 0;
  display: flex;
  align-items: center;
  gap: 8px;
}
.node-label svg { width: 18px; margin-right: 8px; color: var(--accent-deep); vertical-align: -2px; }
.node-label {
  flex: 1;
  min-width: 0;
  overflow: hidden;
  white-space: nowrap;
  text-overflow: ellipsis;
  background: none;
  border: none;
  padding: 4px 6px;
  border-radius: 8px;
  color: var(--ink);
  font: 600 18px/1.5 var(--font-serif);
  text-align: left;
  cursor: pointer;
  transition: color var(--dur) ease;
}
.node-label:hover {
  color: var(--accent-deep);
}
.node-meta {
  flex: none;
  color: var(--muted);
  font-size: 12px;
}
.node-actions {
  flex: none;
  display: inline-flex;
  gap: 2px;
  opacity: 0;
  transition: opacity var(--dur) ease;
}
.category-tree :deep(.el-tree-node__content:hover) .node-actions,
.category-tree :deep(.el-tree-node__content:focus-within) .node-actions {
  opacity: 1;
}
.node-action {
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
.node-action:hover {
  color: var(--accent-deep);
  background: var(--accent-soft);
}
.node-action.danger {
  color: var(--danger);
}
.node-action.danger:hover {
  color: var(--danger);
  background: color-mix(in srgb, var(--danger) 12%, transparent);
}
@media (hover: none), (pointer: coarse) {
  .node-actions {
    opacity: 1;
  }
  .node-action {
    min-width: 44px;
    min-height: 44px;
  }
}
.state {
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 8px;
}
.state-btn {
  align-self: center;
}
@media (max-width: 540px) {
  .category-tree :deep(.el-tree-node__children) { padding-left: 2px; margin-left: 4px; }
  .category-tree :deep(.el-tree-node__content) { padding-left: 0 !important; padding-right: 0; }
  .tree-node { gap: 2px; }
  .node-label { font-size: 16px; }
}
</style>
