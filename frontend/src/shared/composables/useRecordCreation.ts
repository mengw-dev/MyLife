import { shallowRef } from 'vue'
import { ApiError } from '@/shared/api/http'

// 仅对明确的参数、关联记录或业务冲突解除重试锁。断网、未登录和限流不能证明首次写入失败。
export function isRejectedCreation(cause: unknown) {
  return cause instanceof ApiError && !cause.writeUncertain
    && [40001, 40401, 40901, 41301, 41501].includes(cause.code)
}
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
      if (cause instanceof ApiError && (cause.code === conflictCode || isRejectedCreation(cause)
          || (!previous && !cause.writeUncertain))) {
        remember(null)
      }
      throw cause
    }
  }

  return { pending, stored, create, discard: () => remember(null) }
}
