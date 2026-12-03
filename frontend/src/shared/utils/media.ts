import { apiBaseUrl, mockApiEnabled } from '@/shared/api/config'

const photoTypes = ['image/jpeg', 'image/png', 'image/webp', 'image/gif']
export const photoAccept = photoTypes.join(',')
export const photoHint = 'JPEG、PNG、WebP 或 GIF，单张最多 10 MB。'

export function photoValidationError(file: File): string {
  if (file.size > 10 * 1024 * 1024) return '单张照片最多 10 MB。'
  if (file.type && !photoTypes.includes(file.type)) return '请选择 JPEG、PNG、WebP 或 GIF 图片。'
  return ''
}

export function mediaUrl(id: string): string {
  if (mockApiEnabled) {
    return `https://picsum.photos/seed/mylife-media-${id}/640/420`
  }
  return `${apiBaseUrl}/media/${id}/content`
}

export function mediaThumbnailUrl(id: string, size: 'small' | 'medium' = 'small'): string {
  if (mockApiEnabled) return mediaUrl(id)
  return `${apiBaseUrl}/media/${encodeURIComponent(id)}/thumbnail?size=${size}`
}

export function trialIllustrationUrl(id?: string | null, size?: 'small' | 'medium'): string | null {
  if (!id) return null
  const url = `${apiBaseUrl}/trial/illustrations/${encodeURIComponent(id)}`
  return size ? `${url}?size=${size}` : url
}

export function formatFileSize(bytes: number, megabyteDecimals = 1): string {
  if (bytes < 1024) return `${bytes} B`
  if (bytes < 1024 * 1024) return `${(bytes / 1024).toFixed(1)} KB`
  return `${(bytes / 1024 / 1024).toFixed(megabyteDecimals)} MB`
}
