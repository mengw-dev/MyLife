<script setup lang="ts">
import CollectionEmpty from '@/shared/components/CollectionEmpty.vue'
import EditorTimelinePreview from '@/modules/timeline/components/EditorTimelinePreview.vue'
import { computed, ref, watch } from 'vue'
import { todayKey } from '@/shared/utils/date'
import { useAuthStore } from '@/stores/auth'
import type { YearHighlight } from '@/shared/types/entities'
import ReviewNavigation from '../components/review/ReviewNavigation.vue'
import YearHighlightEditor from '../components/review/YearHighlightEditor.vue'
import YearHighlightList from '../components/review/YearHighlightList.vue'
import ReviewCoverPicker from '../components/review/ReviewCoverPicker.vue'
import ResourceState from '@/shared/components/ResourceState.vue'
import AppImage from '@/shared/components/AppImage.vue'
import { useResource } from '@/shared/composables/useResource'
import { useUnsavedGuard } from '@/shared/composables/useUnsavedGuard'
import { useTimelineStore } from '../stores/timeline'
import { isReviewVersionConflict } from '../api/timeline.api'
import { yearProfileApi, type YearProfileForEditing } from '../api/yearProfile.api'
import { useReviewPeriod } from '../composables/useReviewPeriod'
import { mediaThumbnailUrl } from '@/shared/utils/media'
import { ElDropdown, ElDropdownItem, ElDropdownMenu, ElMessageBox, ElSelect, ElOption } from 'element-plus'

const { data, error, loading, retry } = useResource(yearProfileApi.list)
const auth = useAuthStore()
const highlightsAvailable = computed(() => auth.user != null && !auth.user.trial)
const timeline = useTimelineStore()
const { year, query, selectPeriod } = useReviewPeriod('year', confirmYearChange)
const yearSearch = ref('')
const savedYears = computed(() => new Set(data.value?.map(row => row.year) ?? []))
const availableYears = computed(() => {
  const current = Number(todayKey().slice(0, 4))
  const years = new Set([...savedYears.value, year.value])
  for (let y = current - 100; y <= current + 5; y++) years.add(y)
  const term = yearSearch.value.trim()
  if (/^[1-9][0-9]{3}$/.test(term)) years.add(Number(term))
  return [...years].filter(y => String(y).includes(term)).sort((a, b) => b - a)
})
function chooseYear(next: number) {
  selectPeriod(next + '-' + query.value.month)
}
async function confirmYearChange() {
  if (busy.value || uploading.value) return false
  if (!hasUnsavedChanges()) return true
  try {
    await ElMessageBox.confirm('切换年份会放弃本年尚未保存的修改。', '切换年份',
      { confirmButtonText: '放弃并切换', cancelButtonText: '继续编辑' })
    return true
  } catch { return false }
}
const title = ref('')
const summary = ref('')
const cover = ref<string[]>([])
const highlights = ref<YearHighlight[]>([])
const busy = ref(false)
const uploading = ref(false)
const notice = ref('')
const editing = ref(false)
const expectedVersion = ref(0)
const editingBaseline = ref<YearProfileForEditing>()
const latest = ref<YearProfileForEditing>()
const needsReview = ref(false)
const saveError = ref('')
const currentProfile = computed(() => data.value?.find(row => row.year === year.value))
const hasReview = computed(() => !!(currentProfile.value?.title || currentProfile.value?.summary
  || currentProfile.value?.coverMediaId || currentProfile.value?.highlights?.length))
const coverUrl = computed(() => currentProfile.value?.coverMediaId ? mediaThumbnailUrl(currentProfile.value.coverMediaId, 'medium') : '')
const highlightKeys = (items: YearHighlight[] = []) => items.map(({ type, id }) => `${type}:${id}`).join(',')
function shiftYear(delta: number) {
  const next = year.value + delta
  if (next < 1000 || next > 9999) return
  void chooseYear(next)
}
function hasUnsavedChanges() {
  const original = editingBaseline.value
  return editing.value && (title.value !== (original?.title ?? '') || summary.value !== (original?.summary ?? '')
    || cover.value[0] !== (original?.coverMediaId ?? undefined)
    || highlightKeys(highlights.value) !== highlightKeys(original?.highlights))
}
const confirmDiscard = useUnsavedGuard(() => uploading.value || busy.value || hasUnsavedChanges())

async function cancelEditing() {
  if (!busy.value && !uploading.value && await confirmDiscard()) editing.value = false
}
const isSelectedYearValid = () => Number.isInteger(year.value) && year.value >= 1000 && year.value <= 9999
watch(year, () => {
  notice.value = ''
  editing.value = false
})

async function beginEditing() {
  if (busy.value) return
  busy.value = true
  notice.value = ''
  saveError.value = ''
  needsReview.value = false
  latest.value = undefined
  try {
    const profile = await yearProfileApi.read(year.value)
    editingBaseline.value = profile
    expectedVersion.value = profile.version ?? 0
    title.value = profile.title ?? ''
    summary.value = profile.summary ?? ''
    cover.value = profile.coverMediaId ? [profile.coverMediaId] : []
    highlights.value = [...(profile.highlights ?? [])]
    editing.value = true
  } catch (cause) {
    notice.value = cause instanceof Error ? cause.message : '暂时无法读取年度回顾。'
  } finally {
    busy.value = false
  }
}

async function readLatest() {
  const selected = year.value
  const baseline = editingBaseline.value
  try {
    const current = await yearProfileApi.read(selected)
    if (selected === year.value && baseline === editingBaseline.value && needsReview.value) latest.value = current
  } catch {
    if (selected === year.value && baseline === editingBaseline.value && needsReview.value) {
      saveError.value = '暂时无法读取最新年度回顾，当前输入仍保留。'
    }
  }
}

function acceptLatestVersion() {
  if (!latest.value) return
  expectedVersion.value = latest.value.version ?? 0
  latest.value = undefined
  needsReview.value = false
  saveError.value = ''
}

async function saveYearProfile() {
  if (!data.value || !isSelectedYearValid() || busy.value || uploading.value || needsReview.value) return
  busy.value = true
  notice.value = ''
  saveError.value = ''
  try {
    const saved = await yearProfileApi.save(year.value, {
      title: title.value.trim() || null, summary: summary.value.trim() || null, coverMediaId: cover.value[0] ?? null,
      expectedVersion: expectedVersion.value,
      highlights: highlightsAvailable.value ? highlights.value.map(({ type, id }) => ({ type, id })) : undefined,
    })
    data.value = [...data.value.filter(row => row.year !== saved.year), saved]
    notice.value = '年度回顾已保存。'
    editing.value = false
    timeline.invalidateTimelineData()
  } catch (cause) {
    saveError.value = cause instanceof Error ? cause.message : '年度回顾保存失败。'
    needsReview.value = isReviewVersionConflict(cause)
    if (needsReview.value) await readLatest()
  }
  finally { busy.value = false }
}

async function confirmYearProfileDeletion() {
  if (busy.value || uploading.value) return
  const selected = year.value
  const version = currentProfile.value?.version ?? 0
  try {
    await ElMessageBox.confirm(`删除 ${selected} 年的回顾、封面和精选？当年的各类记录会保留。`, '删除年度回顾',
      { type: 'warning', confirmButtonText: '删除回顾', confirmButtonClass: 'danger-confirm', cancelButtonText: '取消' })
  } catch { return }
  busy.value = true
  try {
    await yearProfileApi.remove(selected, version)
    notice.value = '年度回顾已删除。'
    timeline.invalidateTimelineData()
    data.value = data.value?.filter(row => row.year !== selected)
  } catch (cause) {
    if (isReviewVersionConflict(cause)) retry()
  }
  finally { busy.value = false }
}
</script>

<template>
  <section class="annual-page scroll-page">
    <header class="workspace-heading">
      <ReviewNavigation active="year" :query="query" />
      <RouterLink class="timeline-link" :to="{ path: '/timeline', query: { center: year + '-01-01', scale: '.65' } }">查看年鉴 ↗</RouterLink>
    </header>
    <div class="period-switcher">
      <button type="button" aria-label="上年" :disabled="busy || uploading" @click="shiftYear(-1)">
        <svg viewBox="0 0 24 24" aria-hidden="true"><path d="M14 6l-6 6 6 6"/></svg>
      </button>
      <ElSelect id="review-year" aria-label="选择年份" filterable :model-value="year" :disabled="busy || uploading"
        placeholder="选择或输入年份" :filter-method="(term: string) => yearSearch = term"
        @visible-change="yearSearch = ''" @change="chooseYear">
        <ElOption v-for="item in availableYears" :key="item" :value="item" :label="item + ' 年'">
          <span>{{ item }} 年</span><small class="year-status">{{ savedYears.has(item) ? '✓ 已写' : '未写' }}</small>
        </ElOption>
      </ElSelect>
      <button type="button" aria-label="下年" :disabled="busy || uploading" @click="shiftYear(1)">
        <svg viewBox="0 0 24 24" aria-hidden="true"><path d="M10 6l6 6-6 6"/></svg>
      </button>
    </div>
    <ResourceState :loading="loading" :error="error" @retry="retry">
      <article v-if="!editing" :key="year" class="review-spread workspace-panel">
        <div v-if="coverUrl" class="review-cover"><img :src="coverUrl" :alt="`${year} 年封面`"></div>
        <div class="review-body" :class="{ 'is-empty': !hasReview }">
          <p class="review-kicker">年度回顾</p>
          <h2 v-if="!hasReview" class="review-period">{{ year }} 年</h2>
          <h3 v-if="currentProfile?.title" class="review-title">{{ currentProfile.title }}</h3>
          <p v-if="currentProfile?.summary" class="review-summary">{{ currentProfile.summary }}</p>
          <section v-if="currentProfile?.highlights?.length" class="review-highlights" aria-label="年度精选">
            <h3>年度精选</h3>
            <YearHighlightList :items="currentProfile.highlights" />
          </section>
          <CollectionEmpty v-if="!hasReview" compact title="这一年还没有写下回顾" />
          <div class="review-actions">
            <button v-if="!hasReview" type="button" class="primary-link" :disabled="busy" @click="beginEditing">写下本年回顾</button>
            <button v-else type="button" class="quiet-button" :disabled="busy" @click="beginEditing">编辑回顾</button>
            <ElDropdown v-if="savedYears.has(year)" trigger="click" @command="confirmYearProfileDeletion">
              <button type="button" class="workspace-action" :disabled="busy || uploading" aria-label="更多操作">···</button>
              <template #dropdown><ElDropdownMenu><ElDropdownItem>删除这篇回顾</ElDropdownItem></ElDropdownMenu></template>
            </ElDropdown>
            <span role="status" class="review-notice">{{ notice }}</span>
          </div>
        </div>
      </article>
      <form v-else class="annual-form workspace-panel" @submit.prevent="saveYearProfile">
        <EditorTimelinePreview :edit="{
          level: 'year', date: year + '-01-01', title, content: summary,
          coverMediaId: cover[0], dirty: hasUnsavedChanges(),
        }" />
        <div class="review-fields" :class="{ 'has-cover': cover.length > 0 }">
          <label class="field">年度标题<input v-model="title" maxlength="120" :disabled="busy" placeholder="这一年的章节名"></label>
          <label class="field">回顾正文<textarea v-model="summary" maxlength="10000" rows="4" :disabled="busy" placeholder="这一年，有哪些事想留下？"></textarea></label>
          <section class="cover-panel" aria-labelledby="cover-heading">
            <h2 id="cover-heading">年度封面</h2>
            <ReviewCoverPicker v-model="cover" :disabled="busy" @uploading="uploading = $event" />
          </section>
        </div>
        <YearHighlightEditor v-if="highlightsAvailable" v-model="highlights" :year="year" :disabled="busy" />
        <p v-if="saveError" role="alert">{{ saveError }}</p>
        <section v-if="needsReview" class="review-conflict">
          <template v-if="latest">
            <h3>最新保存的年度回顾</h3>
            <strong>{{ latest.title }}</strong>
            <p>{{ latest.summary }}</p>
            <AppImage v-if="latest.coverMediaId" class="conflict-cover" :src="mediaThumbnailUrl(latest.coverMediaId)" alt="最新年度封面" />
            <YearHighlightList v-if="latest.highlights?.length" :items="latest.highlights" />
            <button type="button" class="quiet-button" @click="acceptLatestVersion">已核对，保留我的编辑</button>
          </template>
          <button v-else class="quiet-button" type="button" @click="readLatest">重新读取最新回顾</button>
        </section>
        <footer class="annual-actions">
          <span role="status">{{ notice }}</span>
        <button type="button" class="quiet-button" :disabled="busy || uploading" @click="cancelEditing">取消</button>
          <button type="submit" class="primary-link" :disabled="!data || !!error || loading || busy || uploading || !isSelectedYearValid() || needsReview">{{ busy ? '处理中…' : '保存回顾' }}</button>
        </footer>
      </form>
    </ResourceState>
  </section>
</template>

<style scoped>
.annual-page { max-width:1020px; margin-inline:auto; }
.review-spread { display:grid; grid-template-columns:minmax(0,46%) minmax(0,1fr); gap:clamp(16px,2.6vw,28px); align-items:center; padding:clamp(18px,3vw,32px); }
.review-spread:not(:has(.review-cover)) { grid-template-columns:minmax(0,1fr); }
.review-cover img { width:100%; aspect-ratio:4/3; object-fit:cover; border-radius:14px; border:1px solid var(--line); }
.review-body { min-width:0; }
.review-kicker { margin:0 0 6px; color:var(--warm); font:600 13px/1.5 var(--font-sans); letter-spacing:.17em; }
.review-period { margin:0 0 10px; color:var(--ink); font:600 clamp(28px,3vw,40px)/1.25 var(--font-serif); letter-spacing:-.04em; }
.review-title { margin:0 0 10px; color:var(--ink); font:600 clamp(24px,2.4vw,32px)/1.5 var(--font-serif); }
.review-summary { margin:0; max-width:40em; color:var(--ink-2); font:400 var(--reading-font-size)/1.9 var(--font-sans); white-space:pre-wrap; overflow-wrap:anywhere; }
.review-highlights { margin-top:24px; padding-top:20px; border-top:1px solid var(--line); }
.review-actions { display:flex; align-items:center; gap:10px; flex-wrap:wrap; margin-top:18px; }
.review-notice { color:var(--accent-deep); font:var(--type-meta); }
@media (max-width:640px) { .review-spread { grid-template-columns:minmax(0,1fr); } .review-cover img { aspect-ratio:16/9; } }
.timeline-link { color:var(--accent-deep); font:var(--type-meta); padding-block:8px; }
.timeline-link:hover { text-decoration:underline; }
.annual-form { display:grid; gap:20px; padding:clamp(18px,3vw,32px); }
.year-title { display:grid; grid-template-columns:135px minmax(0,1fr); gap:16px; }
.field { display:grid; min-width:0; gap:7px; align-content:start; font:500 14px/1.5 var(--font-sans); }
.field :deep(.el-select__wrapper) { min-height:45px; }
.year-status { float:right; margin-inline-start:18px; font-size:12px; color:var(--muted); }
.cover-panel h2 { margin:0 0 8px; font:500 14px/1.5 var(--font-sans); }
.annual-actions { display:flex; align-items:center; justify-content:flex-end; gap:10px; padding-top:16px; border-top:1px solid var(--line); }
.annual-actions [role=status] { margin-right:auto; color:var(--muted); font:var(--type-meta); }
.review-conflict p { max-height:160px; overflow:auto; white-space:pre-wrap; overflow-wrap:anywhere; }
.conflict-cover { width:105px; margin-block:8px; }
@media (max-width:520px) {
  .year-title { grid-template-columns:minmax(0,1fr); }
  .field .el-select { max-width:150px; }
}
</style>
