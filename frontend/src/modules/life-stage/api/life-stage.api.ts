import { get, post, put, del } from '@/shared/api/http'
import type { LifeStage } from '@/shared/types/entities'

export interface LifeStageSaveRequest {
  name: string
  startDate: string
  endDate?: string | null
  description?: string | null
  coverMediaId?: string | null
  sortOrder?: number
}

export type LifeStageSnapshot = Pick<LifeStage,
  'name' | 'startDate' | 'endDate' | 'description' | 'coverMediaId' | 'sortOrder'>

export interface LifeStageOrderItem {
  id: string
  sortOrder: number
}

export const lifeStageApi = {
  list: () => get<LifeStage[]>('/life-stages'),
  get: (id: string) => get<LifeStage>(`/life-stages/${id}`),
  create: (payload: LifeStageSaveRequest) => post<{ id: string }>('/life-stages', payload),
  update: (id: string, payload: LifeStageSaveRequest & { expected: LifeStageSnapshot }) => put<null>(`/life-stages/${id}`, payload),
  remove: (id: string) => del<null>(`/life-stages/${id}`),
  reorder: (items: LifeStageOrderItem[]) => put<null>('/life-stages/order', { items }),
  setMedia: (id: string, mediaIds: string[]) => put<null>(`/life-stages/${id}/media`, { mediaIds }),
}