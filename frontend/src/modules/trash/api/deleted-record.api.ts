import { del, get, post } from '@/shared/api/http'
import type { PageResponse } from '@/shared/types/http'

export interface DeletedRecord {
  id: string
  recordType: 'diary' | 'study' | 'event' | 'note'
  title: string | null
  deletedAt: string
  expiresAt: string
}

export const deletedRecordApi = {
  list: (page: number, pageSize: number) => get<PageResponse<DeletedRecord>>('/deleted-records', { page, pageSize }, { quiet: true }),
  restore: (id: string) => post<{ missingMediaCount: number; categoryChanged: boolean }>('/deleted-records/' + id + '/restore'),
  remove: (id: string) => del<null>('/deleted-records/' + id),
}
