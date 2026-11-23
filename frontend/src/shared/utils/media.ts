/** 媒体展示地址：Mock 模式用占位图，真实模式走鉴权内容接口。 */
const MOCK = import.meta.env.VITE_USE_MOCK === 'true'

export function mediaUrl(id: string): string {
  if (MOCK) {
    return `https://picsum.photos/seed/mylife-media-${id}/640/420`
  }
  return `${import.meta.env.VITE_API_BASE}/media/${id}/content`
}

export function formatFileSize(bytes: number, megabyteDecimals = 1): string {
  if (bytes < 1024) return `${bytes} B`
  if (bytes < 1024 * 1024) return `${(bytes / 1024).toFixed(1)} KB`
  return `${(bytes / 1024 / 1024).toFixed(megabyteDecimals)} MB`
}
