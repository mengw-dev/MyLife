import { focusReadingRow } from '@/modules/yearbook/turnState'
import { nextTick, onScopeDispose, ref, watch, type Ref } from 'vue'
import { onBeforeRouteLeave, onBeforeRouteUpdate, useRoute, useRouter } from 'vue-router'
import { useAuthStore } from '@/stores/auth'

interface Position {
  path: string
  top: number
  pageTop: number
  manuscript: number
  closed: string[]
  current?: string
  term: string
  folded: boolean
}

// 正文、搜索或编辑离开时记住两条滚动轴。只回放本账号、本页、同一组条件的状态。
export function useLibraryPosition(list: Ref<HTMLElement | undefined>, closed: Ref<Set<string>>,
  folded: Ref<boolean>, term: Ref<string>, current: () => string | undefined) {
  const route = useRoute()
  const auth = useAuthStore()
  const router = useRouter()
  const generation = auth.generation
  const key = 'mylife.library.' + auth.user?.id + '.position'
  const highlighted = ref<string>()
  const manuscript = ref(0)
  let pending: Position | undefined
  let frame = 0
  const modeScroll = new Map<boolean, { key?: string; top: number; pageTop: number; manuscript: number }>()
  let switchingTo = ''

  function prepareSwitch(fromCatalog: boolean, target: string, id?: string) {
    switchingTo = target
    modeScroll.set(fromCatalog, {
      key: id, top: list.value?.scrollTop ?? 0, pageTop: window.scrollY,
      manuscript: document.querySelector('.library-reading')?.scrollTop ?? 0,
    })
  }
  function restoreSwitch(catalog: boolean) {
    if (route.fullPath !== switchingTo) return false
    switchingTo = ''
    const cached = modeScroll.get(catalog)
    if (!cached || cached.key !== current() || !list.value) return false
    list.value.scrollTop = cached.top
    window.scrollTo({ top: cached.pageTop })
    manuscript.value = cached.manuscript
    return true
  }
  watch(() => [route.query.q, route.query.types, route.query.page, route.query.chapter], (next, previous) => {
    if (previous.some((value, i) => value !== next[i])) modeScroll.clear()
  })

  let editingKey: string | undefined

  function remember(id = current()) {
    if (route.name !== 'library' || generation !== auth.generation || !list.value) return
    pending = {
      path: route.fullPath, top: list.value.scrollTop, pageTop: window.scrollY,
      manuscript: document.querySelector('.library-reading')?.scrollTop ?? 0,
      closed: [...closed.value], current: id, term: term.value, folded: folded.value,
    }
    try { sessionStorage.setItem(key, JSON.stringify(pending)) } catch { /* 仍可在当前页面内恢复。 */ }
  }

  function restore() {
    if (!list.value || route.name !== 'library' || generation !== auth.generation) return false
    const path = route.fullPath
    try {
      pending ??= JSON.parse(sessionStorage.getItem(key) || 'null')
    } catch { /* 浏览器仅允许内存状态。 */ }
    const position = pending
    if (!position || !Array.isArray(position.closed)) return false
    if (position.path !== path) {
      if (!editingKey || editingKey !== route.query.item) return false
      const original = router.resolve(position.path)
      if (['page', 'q', 'types', 'chapter', 'from', 'to', 'stageId'].some(key => route.query[key] !== original.query[key])) return false
    }
    editingKey = undefined
    pending = undefined
    try { sessionStorage.removeItem(key) } catch { /* Optional. */ }
    closed.value = new Set(position.closed)
    highlighted.value = position.current
    folded.value = position.folded
    term.value = position.term
    manuscript.value = position.manuscript
    cancelAnimationFrame(frame)
    void nextTick(() => {
      if (path !== route.fullPath || !list.value) return
      frame = requestAnimationFrame(() => {
        if (path !== route.fullPath || !list.value) return
        list.value.scrollTop = position.top
        window.scrollTo({ top: position.pageTop })
        const row = [...list.value.querySelectorAll<HTMLElement>('[data-key]')]
          .find(element => element.dataset.key === position.current)
        focusReadingRow(row)
      })
    })
    return true
  }
  onBeforeRouteLeave(() => { remember(highlighted.value ?? current()) })
  onBeforeRouteUpdate(to => {
    if (to.name === 'library-edit') {
      editingKey = 'diary-' + to.params.id
      remember(editingKey)
    } else if (to.name === 'library-new') remember()
  })
  watch(() => route.fullPath, () => {
    manuscript.value = 0
    highlighted.value = undefined
  })
  onScopeDispose(() => cancelAnimationFrame(frame))
  return { remember, restore, highlighted, manuscript, prepareSwitch, restoreSwitch }
}
