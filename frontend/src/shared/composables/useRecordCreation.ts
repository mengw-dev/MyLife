import { shallowRef } from 'vue'
import { ApiError } from '@/shared/api/http'
interface PendingCreation<T> {
  requestKey: string
  request: T
}

export function useRecordCreation<T>(
  draftKey: string,
  send: (request: T, requestKey: string) => Promise<{ id: string }>,
  validRequest: (request: Partial<T>) => boolean,
  conflictCode: number,
  requestKey?: string,
) {
  const key = draftKey + ':pending-create'
  const pending = shallowRef<PendingCreation<T> | null>(null)
  try {
    const saved = JSON.parse(sessionStorage.getItem(key) ?? 'null')
    if (typeof saved?.requestKey === 'string' && saved.request && validRequest(saved.request)) pending.value = saved
  } catch { /* 存储不可用时仍可在当前页面重试。 */ }
  const stored = shallowRef(true)

  function remember(attempt: PendingCreation<T> | null) {
    pending.value = attempt
    try {
      if (attempt) sessionStorage.setItem(key, JSON.stringify(attempt))
      else sessionStorage.removeItem(key)
      stored.value = true
    } catch {
      stored.value = false
    }
  }

  async function create(request: T) {
    const previous = pending.value
    const attempt = previous ?? { requestKey: requestKey ?? crypto.randomUUID(), request }
    remember(attempt)
    try {
      const result = await send(attempt.request, attempt.requestKey)
      remember(null)
      return result
    } catch (cause) {
      // 重试时的鉴权或网络失败，无法否定首次请求已经写入。
      if (cause instanceof ApiError && (cause.code === conflictCode || (!previous && !cause.writeUncertain))) {
        remember(null)
      }
      throw cause
    }
  }

  return { pending, stored, create, discard: () => remember(null) }
}
