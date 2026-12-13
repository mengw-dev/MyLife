import { ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessageBox } from 'element-plus'
import { useAuthStore } from '@/stores/auth'
import { hasUnsavedChanges } from '@/shared/composables/useUnsavedGuard'
import { usePreviewStore } from '@/stores/preview'
import { PATHS } from '@/shared/constants/paths'

export function useSessionExit() {
  const auth = useAuthStore()
  const preview = usePreviewStore()
  const router = useRouter()
  const exiting = ref(false)

  async function exitSession() {
    if (exiting.value) return
    exiting.value = true
    const generation = auth.generation
    try {
      if (auth.user?.trial || preview.hasDraft || hasUnsavedChanges()) {
        const trial = auth.user?.trial
        const title = trial ? '退出体验' : '退出登录'
        const message = trial ? '退出会清除本次体验数据和草稿。' : '退出会丢弃未保存的修改并清除本标签页的本机草稿。'
        await ElMessageBox.confirm(message, title, {
          confirmButtonText: '退出',
          cancelButtonText: '继续编辑',
          type: 'warning',
        })
      }
      if (auth.generation !== generation) return
      await auth.logout()
      await router.replace(PATHS.login)
    } catch { /* The request layer displays errors. */ }
    finally { exiting.value = false }
  }

  return { exitSession, exiting }
}
