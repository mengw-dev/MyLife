import { mockApiEnabled } from '@/shared/api/config'

// 只广播随机代际，不在跨标签存储中保存身份、凭据或草稿。
const key = 'mylife.sessionChange'
function readMarker() {
  try { return localStorage.getItem(key) } catch { return null }
}
let observed = readMarker()

export function announceSessionChange() {
  if (mockApiEnabled) return
  try {
    const marker = crypto.randomUUID()
    localStorage.setItem(key, marker)
    observed = marker
  } catch { /* 存储受限时仍有请求头与服务端会话核对。 */ }
}

export function observeSessionChanges(onChange: () => void) {
  if (mockApiEnabled) return
  function check() {
    const current = readMarker()
    if (current === observed) return
    observed = current
    onChange()
  }
  window.addEventListener('storage', event => {
    if (event.key === key || event.key === null) check()
  })
  // 离开后台或从浏览器缓存恢复时，补查冻结期间的变化。
  window.addEventListener('pageshow', check)
  document.addEventListener('visibilitychange', () => {
    if (!document.hidden) check()
  })
}
