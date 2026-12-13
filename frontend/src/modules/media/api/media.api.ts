import { get, post, put, del } from '@/shared/api/http'
import { mockApiEnabled } from '@/shared/api/config'
import type { MediaFile } from '@/shared/types/entities'
import type { PageResponse } from '@/shared/types/http'
import { mediaUrl } from '@/shared/utils/media'

const BASE = '/media'

export interface MockMediaUploadRequest {
  originalName: string
  mimeType: string
  sizeBytes: number
  description: string | null
  takenDate?: string | null
}

export interface MediaMetadataUpdateRequest {
  description: string | null
  takenDate?: string | null
  expected?: Pick<MediaFile, 'description' | 'takenDate'>
}

export const mediaApi = {
  list: (page: number, pageSize: number, q?: string, ownedOnly?: boolean) =>
    get<PageResponse<MediaFile>>(BASE, {
      page, pageSize, q: q || undefined, ownedOnly: ownedOnly || undefined,
    }, { quiet: true }),

  detail: (id: string) => get<MediaFile>(`${BASE}/${id}`),

  updateMetadata: (id: string, request: MediaMetadataUpdateRequest) =>
    put<MediaFile>(`${BASE}/${id}`, request, { quiet: true }),

  remove: (id: string) => del<null>(`${BASE}/${id}`),

  /** 上传：Mock 提交 JSON 元信息，真实模式提交 FormData（file 字段，可选 description） */
  upload: (file: File, description?: string, takenDate?: string) => {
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
  },

  /** 图片展示地址：Mock 为占位图，真实为鉴权内容接口 */
  url: mediaUrl,
}
