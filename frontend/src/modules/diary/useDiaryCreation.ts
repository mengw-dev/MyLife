import { shallowRef } from 'vue'
import { ApiError } from '@/shared/api/http'
import { diaryApi, type DiarySaveRequest } from './api/diary.api'

interface PendingDiaryCreation {
  requestKey: string
  request: DiarySaveRequest
}

function readPendingCreation(key: string): PendingDiaryCreation | null {
  try {
    const pending = JSON.parse(sessionStorage.getItem(key) ?? 'null')
    const request = pending?.request
    if (typeof pending?.requestKey === 'string' && typeof request?.title === 'string'
      && typeof request.content === 'string' && typeof request.recordDate === 'string'
      && Array.isArray(request.mediaIds) && request.mediaIds.every((id: unknown) => typeof id === 'string')
      && (request.stageId == null || typeof request.stageId === 'string')) return pending
  } catch { /* 存储不可用时，本页仍能用原标识重试。 */ }
  return null
}

export function useDiaryCreation(draftKey: string) {
  const key = draftKey + ':pending-create'
  const pending = shallowRef(readPendingCreation(key))
  const stored = shallowRef(true)

  function remember(attempt: PendingDiaryCreation | null) {
    pending.value = attempt
    try {
      if (attempt) sessionStorage.setItem(key, JSON.stringify(attempt))
      else sessionStorage.removeItem(key)
      stored.value = true
    } catch {
      stored.value = false
    }
  }

  async function create(request: DiarySaveRequest) {
    const previous = pending.value
    const attempt = previous ?? { requestKey: crypto.randomUUID(), request }
    remember(attempt)
    try {
      const result = await diaryApi.create(attempt.request, attempt.requestKey)
      remember(null)
      return result
    } catch (cause) {
      // 重试时的鉴权或网络失败，无法否定首次请求已经写入。
      if (cause instanceof ApiError && (cause.code === 40904 || (!previous && !cause.writeUncertain))) {
        remember(null)
      }
      throw cause
    }
  }

  return { pending, stored, create, discard: () => remember(null) }
}
