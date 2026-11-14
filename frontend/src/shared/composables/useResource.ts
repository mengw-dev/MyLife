import { ref, shallowRef, watchEffect } from 'vue'

export function useResource<T>(load: () => Promise<T>) {
  const data = shallowRef<T>()
  const error = ref('')
  const loading = ref(true)
  const revision = ref(0)

  watchEffect((onCleanup) => {
    void revision.value
    let current = true
    onCleanup(() => { current = false })
    data.value = undefined
    error.value = ''
    loading.value = true
    void load().then((value) => {
      if (current) data.value = value
    }).catch((cause: unknown) => {
      if (current) error.value = cause instanceof Error ? cause.message : '暂时无法加载，请重试'
    }).finally(() => {
      if (current) loading.value = false
    })
  })

  return { data, error, loading, retry: () => { revision.value++ } }
}
