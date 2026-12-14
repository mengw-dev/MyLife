import { computed, ref, watch } from 'vue'
import { useAuthStore } from '@/stores/auth'

// 偏好按账号保存。体验账号每次登录都会变更 ID，沿用同一标签页的体验偏好。
const choice = ref(true)
const storageFailed = ref(false)
let activeKey = ''
let lastVisit = ''

export function useCoverPreference() {
  const auth = useAuthStore()
  const key = computed(() => 'mylife.showCover.' + (auth.user?.trial ? 'trial' : auth.user?.id))
  const storage = () => auth.user?.trial ? sessionStorage : localStorage

  watch(key, value => {
    if (activeKey === value) return
    activeKey = value
    storageFailed.value = false
    try { choice.value = storage().getItem(value) !== 'off' }
    catch { choice.value = true }
  }, { immediate: true })

  function setEnabled(enabled: boolean) {
    choice.value = enabled
    try {
      storage().setItem(key.value, enabled ? 'on' : 'off')
      storageFailed.value = false
    } catch { storageFailed.value = true }
  }

  function takeFirstOpening() {
    if (!auth.user || !choice.value) return false
    const visit = auth.user.id + '.' + auth.generation
    if (lastVisit === visit) return false
    lastVisit = visit
    try {
      const marker = 'mylife.coverSeen.' + auth.user.id
      if (sessionStorage.getItem(marker)) return false
      sessionStorage.setItem(marker, '1')
    } catch { /* 存储受限时，本次页面会话仍只自动开卷一次。 */ }
    return true
  }

  return { enabled: computed(() => choice.value), storageFailed, setEnabled, takeFirstOpening }
}
