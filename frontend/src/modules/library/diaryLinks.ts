import type { LocationQuery, Router } from 'vue-router'
import { listOrigin } from '@/shared/utils/listOrigin'
import { libraryPageSize } from './library'
import { readPageNumber } from '@/shared/utils/pagination'
import { PATHS } from '@/shared/constants/paths'

// 旧的日记列表默认每页 10 条，记录库按 20 条定位原先的第一条记录。
export function diaryCatalog(query: LocationQuery) {
  const offset = (readPageNumber(query.page) - 1) * readPageNumber(query.pageSize, 10, 100)
  return { name: 'library', query: {
    types: 'diary', q: query.keyword || query.q, from: query.from, to: query.to,
    stageId: query.stageId, page: offset >= libraryPageSize ? Math.floor(offset / libraryPageSize) + 1 : undefined,
  } }
}

export function diaryOrigin(query: LocationQuery, date: string, router: Router) {
  const day = listOrigin(query.fromDay, PATHS.timelineDay(date))
  if (day) return day.query
  const list = listOrigin(query.fromList, PATHS.diaries)
  if (list) return { source: 'diaries', back: router.resolve(diaryCatalog(list.query)).fullPath }
  if (typeof query.fromSearch === 'string' && /^\/search(?:\?|$)/.test(query.fromSearch)) {
    return { source: 'search', back: query.fromSearch }
  }
  return { source: query.source, back: query.back, fromYearbook: query.fromYearbook,
    types: query.types, stageId: query.stageId, center: query.center, scale: query.scale, offset: query.offset }
}
