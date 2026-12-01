/** 媒体展示地址：Mock 模式用占位图，真实模式走鉴权内容接口。 */
const MOCK = import.meta.env.VITE_USE_MOCK === 'true'

const photoTypes = ['image/jpeg', 'image/png', 'image/webp', 'image/gif']
export const photoAccept = photoTypes.join(',')
export const photoHint = 'JPEG、PNG、WebP 或 GIF，单张最多 10 MB。'

export function photoValidationError(file: File): string {
  if (file.size > 10 * 1024 * 1024) return '单张照片最多 10 MB。'
  if (file.type && !photoTypes.includes(file.type)) return '请选择 JPEG、PNG、WebP 或 GIF 图片。'
  return ''
}

export function mediaUrl(id: string): string {
  if (MOCK) {
    return `https://picsum.photos/seed/mylife-media-${id}/640/420`
  }
  return `${import.meta.env.VITE_API_BASE}/media/${id}/content`
}

export function mediaThumbnailUrl(id: string, size: 'small' | 'medium' = 'small'): string {
  if (MOCK) return mediaUrl(id)
  return `${import.meta.env.VITE_API_BASE}/media/${encodeURIComponent(id)}/thumbnail?size=${size}`
}

export function trialIllustrationUrl(id?: string | null): string | null {
  return id ? `${import.meta.env.VITE_API_BASE}/trial/illustrations/${encodeURIComponent(id)}` : null
}

export function formatFileSize(bytes: number, megabyteDecimals = 1): string {
  if (bytes < 1024) return `${bytes} B`
  if (bytes < 1024 * 1024) return `${(bytes / 1024).toFixed(1)} KB`
  return `${(bytes / 1024 / 1024).toFixed(megabyteDecimals)} MB`
}
