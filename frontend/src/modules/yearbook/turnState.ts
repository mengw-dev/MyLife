import { onScopeDispose, ref, watch, type InjectionKey } from 'vue'

export const inPlaceTurnKey: InjectionKey<(delta: number, target: 'day' | 'index') => void> = Symbol('in-place-turn')
export const bookInMotion = ref(false)

// 返回时先恢复滚动位置，等翻页结束、目标解除 inert 后再恢复键盘焦点。
export function focusReadingRow(row?: HTMLElement) {
  if (!row) return
  const focus = () => { if (row.isConnected) row.focus({ preventScroll: true }) }
  if (bookInMotion.value) watch(bookInMotion, focus, { once: true })
  else focus()
}

// 仅持有当前视图的页码查询，卸载后不缓存任何账号的日期。
let getDates: (() => string[]) | undefined
export function bindBookPages(read: () => string[]) {
  getDates = read
  onScopeDispose(() => { if (getDates === read) getDates = undefined })
}
export function bookPage(date: unknown) {
  return (getDates?.().indexOf(String(date)) ?? -1) + 1
}

// 合书不写入开卷偏好，也不给旧链接添加永久性的封面状态。
let seal: { destination: string; generation: number } | undefined
export function requestCover(destination: string, generation: number) {
  const ticket = { destination, generation }
  seal = ticket
  return () => { if (seal === ticket) seal = undefined }
}
export function isCoverRequested(path: string, generation: number) {
  return seal?.destination === path && seal.generation === generation
}
export function takeCover(path: string, generation: number) {
  const matched = isCoverRequested(path, generation)
  seal = undefined
  return matched
}
