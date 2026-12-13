import { get, put, del } from '@/shared/api/http'
import { uploadMedia } from '@/shared/api/mediaUpload'
import type { MediaFile } from '@/shared/types/entities'
import type { PageResponse } from '@/shared/types/http'
import { mediaUrl } from '@/shared/utils/media'

const BASE = '/media'

export type { MockMediaUploadRequest } from '@/shared/api/mediaUpload'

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

  upload: uploadMedia,

  /** 图片展示地址：Mock 为占位图，真实为鉴权内容接口 */
  url: mediaUrl,
}
