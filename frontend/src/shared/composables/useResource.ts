import { ref, shallowRef, watchEffect } from 'vue'

export function useResource<T>(load: () => Promise<T>) {
  const data = shallowRef<T>()
  const error = ref('')
  const loading = ref(true)
  const reloadCount = ref(0)

  watchEffect((onCleanup) => {
    void reloadCount.value
    let requestIsCurrent = true
    onCleanup(() => { requestIsCurrent = false })
    data.value = undefined
    error.value = ''
    loading.value = true
    void load().then((value) => {
      if (requestIsCurrent) data.value = value
    }).catch((cause: unknown) => {
      if (requestIsCurrent) error.value = cause instanceof Error ? cause.message : '暂时无法加载，请重试'
    }).finally(() => {
      if (requestIsCurrent) loading.value = false
    })
  })

  return { data, error, loading, retry: () => { reloadCount.value++ } }
}
