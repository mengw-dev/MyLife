import { onBeforeRouteLeave, onBeforeRouteUpdate } from 'vue-router'
import { ElMessageBox } from 'element-plus'
import { onMounted, onUnmounted } from 'vue'
import { useAuthStore } from '@/stores/auth'

const editors = new Set<() => boolean>()
export function hasUnsavedChanges() {
  return [...editors].some(check => check())
}

export function useUnsavedGuard(isDirty: () => boolean, message = '当前有未保存的修改，确定离开吗？') {
  const auth = useAuthStore()
  const generation = auth.generation
  const pending = () => auth.generation === generation && isDirty()

  function beforeUnload(event: BeforeUnloadEvent) {
    if (pending()) {
      event.preventDefault()
      event.returnValue = ''
    }
  }
  onMounted(() => {
    editors.add(pending)
    window.addEventListener('beforeunload', beforeUnload)
  })
  onUnmounted(() => {
    editors.delete(pending)
    window.removeEventListener('beforeunload', beforeUnload)
  })
  async function confirmLeave() {
    if (!pending()) return true
    try {
      await ElMessageBox.confirm(message, '未保存的修改', {
        type: 'warning',
        confirmButtonText: '离开',
        cancelButtonText: '留下',
      })
      return true
    } catch {
      return !pending()
    }
  }
  onBeforeRouteLeave(confirmLeave)
  onBeforeRouteUpdate((to, from) => {
    const changingDraft = ['library-new', 'manage-diary-new', 'manage-note-new'].includes(String(from.name))
      && to.query.draft !== from.query.draft
    const changingPage = from.name === 'library' && to.fullPath !== from.fullPath
    if (changingPage || changingDraft || to.params.id !== from.params.id) return confirmLeave()
    return true
  })
}
