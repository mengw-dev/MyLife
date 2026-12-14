import { computed, onScopeDispose, ref, shallowRef } from 'vue'
import { useAuthStore } from '@/stores/auth'

export const cloudDraftKeyPattern = /^(?:edit\.[1-9]\d{0,18}|new\.[0-9a-f]{8}(?:-[0-9a-f]{4}){3}-[0-9a-f]{12})$/

export interface CloudDraftSnapshot<Fields> {
  revision: number
  fields?: Fields | null
}

interface CloudDraftOptions<Fields> {
  key: string
  localKey: string
  available: boolean
  gateway: {
    get(key: string): Promise<CloudDraftSnapshot<Fields>>
    save(key: string, revision: number, fields: Fields): Promise<CloudDraftSnapshot<Fields>>
    discard(key: string, revision: number): Promise<CloudDraftSnapshot<Fields>>
  }
  equals(a?: Fields | null, b?: Fields | null): boolean
  valid(fields: Fields): boolean
  forCopy(fields: Fields): Fields
  isConflict(cause: unknown): boolean
}

export function useCloudDraft<Fields>({
  key, localKey, available, gateway, equals, valid, forCopy, isConflict,
}: CloudDraftOptions<Fields>) {
  const auth = useAuthStore()
  const generation = auth.generation
  const enabled = available && !!auth.user && !auth.user.trial
  const remote = shallowRef<Fields | null>(null)
  const revision = ref<number>()
  const status = ref<'idle' | 'waiting' | 'syncing' | 'saved' | 'local' | 'conflict'>('idle')
  const local = shallowRef<Fields | null>(null)
  const pendingClear = ref(false)
  let reconnecting: Promise<void> | undefined
  let readSequence = 0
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

  async function readSnapshot(localFields?: Fields, reconnect = false) {
    if (!enabled) return null
    const sequence = ++readSequence
    try {
      const result = await gateway.get(key)
      if (!active || auth.generation !== generation || sequence !== readSequence) return null
      remote.value = result.fields ?? null
      // 重连读取期间仍可输入：用此刻的内容核对，不能把刚读到的修订号当作用户已看过。
      const current = reconnect ? local.value : localFields
      const changedElsewhere = result.revision > 0 && lastKnownRevision !== result.revision
      const unseen = reconnect && !localFields && !!remote.value
      if (!equals(current, remote.value) && (unseen || (changedElsewhere && (!!current || reconnect)))) {
        status.value = 'conflict'
        return null
      }
      remember(result.revision)
      status.value = remote.value ? 'saved' : 'idle'
      return current ? null : remote.value
    } catch {
      if (active && auth.generation === generation && sequence === readSequence) status.value = 'local'
      return null
    }
  }

  function initialize(localFields?: Fields) {
    return readSnapshot(localFields)
  }

  function schedule() {
    clearTimeout(timer)
    if (!enabled || !active || auth.generation !== generation || paused || request
      || status.value === 'conflict' || revision.value === undefined) return
    if (equals(local.value, remote.value)) {
      pendingClear.value = false
      status.value = local.value ? 'saved' : 'idle'
      return
    }
    if (local.value && !valid(local.value)) {
      status.value = 'local'
      return
    }
    status.value = 'waiting'
    timer = setTimeout(() => { void sync() }, 900)
  }

  async function publishConflict() {
    status.value = 'conflict'
    const sequence = ++readSequence
    try {
      const result = await gateway.get(key)
      if (active && auth.generation === generation && sequence === readSequence) {
        remote.value = result.fields ?? null
        revision.value = result.revision
      }
    } catch { /* Keep the local version available for a later retry. */ }
  }

  async function sync() {
    if (!active || auth.generation !== generation || paused || request
      || revision.value === undefined || status.value === 'conflict') return
    const sent = local.value
    const expected = revision.value
    status.value = 'syncing'
    request = (async () => {
      try {
        const result = sent
          ? await gateway.save(key, expected, sent)
          : await gateway.discard(key, expected)
        if (!active || auth.generation !== generation) return
        remote.value = result.fields ?? null
        remember(result.revision)
        if (!sent) pendingClear.value = false
        status.value = sent ? 'saved' : 'idle'
      } catch (cause) {
        if (!active || auth.generation !== generation) return
        if (isConflict(cause)) await publishConflict()
        else status.value = 'local'
      }
    })()
    await request
    request = undefined
    if (local.value !== sent) schedule()
  }

  function setFields(fields: Fields | null) {
    pendingClear.value = enabled && !fields && (!!remote.value || !!request)
    local.value = fields
    schedule()
  }

  async function retry() {
    if (!enabled || !active || paused || status.value !== 'local' || auth.generation !== generation) return
    if (reconnecting) return reconnecting
    if (revision.value === undefined) {
      reconnecting = readSnapshot(local.value ?? undefined, true).then(() => {})
      try { await reconnecting }
      finally { reconnecting = undefined }
    }
    schedule()
  }

  // 恢复到正式版本并快速离开时，先等正在保存的版本落定，再清除这一份云稿。
  async function settleClear() {
    if (!pendingClear.value) return
    await request
    if (!pendingClear.value || local.value || !remote.value) return
    clearTimeout(timer)
    await sync()
  }

  async function pause() {
    paused = true
    clearTimeout(timer)
    await reconnecting
    await request
  }

  function resume() {
    paused = false
    schedule()
  }

  async function discard() {
    await pause()
    if (enabled && active && auth.generation === generation && revision.value !== undefined && remote.value && status.value !== 'conflict') {
      try {
        const result = await gateway.discard(key, revision.value)
        if (!active || auth.generation !== generation) return
        remember(result.revision)
        remote.value = null
        pendingClear.value = false
      }
      catch (cause) { resume(); throw cause }
    }
  }

  async function chooseRemote() {
    const sequence = ++readSequence
    const result = await gateway.get(key)
    if (!active || auth.generation !== generation || sequence !== readSequence) throw new Error('编辑页已切换')
    remember(result.revision)
    remote.value = result.fields ?? null
    local.value = remote.value
    pendingClear.value = false
    status.value = local.value ? 'saved' : 'idle'
    return local.value
  }

  async function saveCopy() {
    if (!local.value || !active || auth.generation !== generation) return null
    const draft = 'new.' + crypto.randomUUID()
    await gateway.save(draft, 0, forCopy(local.value))
    return draft
  }

  if (enabled) window.addEventListener('online', retry)
  onScopeDispose(() => {
    active = false
    clearTimeout(timer)
    if (enabled) window.removeEventListener('online', retry)
  })

  const publishRevision = computed(() => enabled && status.value !== 'conflict' ? revision.value ?? lastKnownRevision ?? 0 : undefined)
  const safelySynced = computed(() => status.value === 'saved' && equals(local.value, remote.value))
  return { enabled, status, remote, publishRevision, safelySynced, initialize, setFields, retry, pause, resume,
    discard, chooseRemote, saveCopy, publishConflict, pendingClear, settleClear }
}
