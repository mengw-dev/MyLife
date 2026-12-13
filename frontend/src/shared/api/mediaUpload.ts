import type { MediaFile } from '@/shared/types/entities'
import { mockApiEnabled } from './config'
import { post } from './http'

const BASE = '/media'

export interface MockMediaUploadRequest {
  originalName: string
  mimeType: string
  sizeBytes: number
  description: string | null
  takenDate?: string | null
}

/** 上传：Mock 提交 JSON 元信息，真实模式提交 FormData（file 字段，可选 description） */
export function uploadMedia(file: File, description?: string, takenDate?: string) {
  if (mockApiEnabled) {
    const request: MockMediaUploadRequest = {
      originalName: file.name,
      mimeType: file.type || 'application/octet-stream',
      sizeBytes: file.size,
      description: description || null,
      takenDate: takenDate || null,
    }
    return post<MediaFile>(BASE, request, { quiet: true })
  }
  const form = new FormData()
  form.append('file', file)
  if (description) form.append('description', description)
  if (takenDate) form.append('takenDate', takenDate)
  return post<MediaFile>(BASE, form, { quiet: true })
}
