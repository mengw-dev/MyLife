import { computed, onScopeDispose, ref, shallowRef } from 'vue'
import { useAuthStore } from '@/stores/auth'
import { validDateKey } from '@/shared/utils/date'
import { cloudDiaryAvailable, diaryDraftApi, isCloudDraftConflict, type DiaryDraftFields } from './api/diaryDraft.api'

function sameFields(a?: DiaryDraftFields | null, b?: DiaryDraftFields | null) {
  return !a || !b ? !a && !b : a.title === b.title && a.content === b.content && a.recordDate === b.recordDate
    && (a.stageId ?? null) === (b.stageId ?? null) && (a.baseVersion ?? null) === (b.baseVersion ?? null)
    && a.mediaIds.join(',') === b.mediaIds.join(',')
}

export function useCloudDiaryDraft(key: string, localKey: string) {
  const auth = useAuthStore()
  const generation = auth.generation
  const enabled = cloudDiaryAvailable && !!auth.user && !auth.user.trial
    && /^(?:edit\.[1-9]\d{0,18}|new\.[0-9a-f]{8}(?:-[0-9a-f]{4}){3}-[0-9a-f]{12})$/.test(key)
  const remote = shallowRef<DiaryDraftFields | null>(null)
  const revision = ref<number>()
  const status = ref<'idle' | 'waiting' | 'syncing' | 'saved' | 'local' | 'conflict'>('idle')
  let local: DiaryDraftFields | null = null
  let timer: ReturnType<typeof setTimeout> | undefined
  let request: Promise<void> | undefined
  let active = true
  let paused = false
  const revisionKey = localKey + ':cloud-revision'
  let lastKnownRevision: number | undefined
  try {
    const saved = sessionStorage.getItem(revisionKey)
    if (saved !== null && /^\d+$/.test(saved) && Number.isSafeInteger(Number(saved))) lastKnownRevision = Number(saved)
  } catch { /* The editor can still use the server snapshot. */ }

  function remember(value: number) {
    revision.value = value
    lastKnownRevision = value
    try { sessionStorage.setItem(revisionKey, String(value)) } catch { /* Draft remains available in the editor. */ }
  }

  async function initialize(localFields?: DiaryDraftFields) {
    if (!enabled) return null
    try {
      const result = await diaryDraftApi.get(key)
      if (!active || auth.generation !== generation) return null
      remote.value = result.fields ?? null
      if (localFields && lastKnownRevision !== result.revision && !sameFields(localFields, remote.value)) {
        if (result.revision > 0) {
          status.value = 'conflict'
          return null
        }
      }
      remember(result.revision)
      status.value = remote.value ? 'saved' : 'idle'
      return localFields ? null : remote.value
    } catch {
      status.value = 'local'
      return null
    }
  }

  function schedule() {
    clearTimeout(timer)
    if (!enabled || paused || request || status.value === 'conflict' || revision.value === undefined) return
    if (sameFields(local, remote.value)) {
      status.value = local ? 'saved' : 'idle'
      return
    }
    if (local && !validDateKey(local.recordDate)) {
      status.value = 'local'
      return
    }
    status.value = 'waiting'
    timer = setTimeout(() => { void sync() }, 900)
  }

  async function publishConflict() {
    status.value = 'conflict'
    try {
      const result = await diaryDraftApi.get(key)
      if (active && auth.generation === generation) {
        remote.value = result.fields ?? null
        revision.value = result.revision
      }
    } catch { /* Keep the local version available for a later retry. */ }
  }

  async function sync() {
    if (!active || paused || request || revision.value === undefined || status.value === 'conflict') return
    const sent = local
    const expected = revision.value
    status.value = 'syncing'
    request = (async () => {
      try {
        const result = sent
          ? await diaryDraftApi.save(key, expected, sent)
          : await diaryDraftApi.discard(key, expected)
        if (!active || auth.generation !== generation) return
        remote.value = result.fields ?? null
        remember(result.revision)
        status.value = sent ? 'saved' : 'idle'
      } catch (cause) {
        if (!active || auth.generation !== generation) return
        if (isCloudDraftConflict(cause)) await publishConflict()
        else status.value = 'local'
      }
    })()
    await request
    request = undefined
    if (local !== sent) schedule()
  }

  function setFields(fields: DiaryDraftFields | null) {
    local = fields
    schedule()
  }

  async function retry() {
    if (status.value === 'conflict') return
    if (revision.value === undefined) {
      const recovered = await initialize(local ?? undefined)
      if (recovered && !local) {
        // 恢复连接时可能首次读到云稿。等待用户选择，空表单不能将它清空。
        status.value = 'conflict'
        return
      }
    }
    schedule()
  }

  async function pause() {
    paused = true
    clearTimeout(timer)
    await request
  }

  function resume() {
    paused = false
    schedule()
  }

  async function discard() {
    await pause()
    if (enabled && revision.value !== undefined && remote.value && status.value !== 'conflict') {
      try { await diaryDraftApi.discard(key, revision.value) }
      catch (cause) { resume(); throw cause }
    }
  }

  async function chooseRemote() {
    const result = await diaryDraftApi.get(key)
    remember(result.revision)
    remote.value = result.fields ?? null
    local = remote.value
    status.value = local ? 'saved' : 'idle'
    return local
  }

  async function saveCopy() {
    if (!local) return null
    const draft = 'new.' + crypto.randomUUID()
    await diaryDraftApi.save(draft, 0, { ...local, baseVersion: null })
    return draft
  }

  if (enabled) window.addEventListener('online', retry)
  onScopeDispose(() => {
    active = false
    clearTimeout(timer)
    if (enabled) window.removeEventListener('online', retry)
  })

  const publishRevision = computed(() => enabled && status.value !== 'conflict' ? revision.value ?? lastKnownRevision ?? 0 : undefined)
  const safelySynced = computed(() => status.value === 'saved' && sameFields(local, remote.value))
  return { enabled, status, remote, publishRevision, safelySynced, initialize, setFields, retry, pause, resume,
    discard, chooseRemote, saveCopy, publishConflict }
}
