import { onScopeDispose, ref, shallowRef } from 'vue'
import type { PageResponse } from '@/shared/types/http'

export function useLatestPage<T>() {
  const records = shallowRef<T[]>([])
  const total = ref(0)
  const loading = ref(true)
  const failed = ref(false)
  let requestVersion = 0

  onScopeDispose(() => { requestVersion++ })

  async function loadPage(request: () => Promise<PageResponse<T>>) {
    const version = ++requestVersion
    loading.value = true
    failed.value = false
    try {
      const result = await request()
      if (version !== requestVersion) return
      records.value = result.records
      total.value = result.total
    } catch {
      if (version === requestVersion) failed.value = true
    } finally {
      if (version === requestVersion) loading.value = false
    }
  }

  return { records, total, loading, failed, loadPage }
}
