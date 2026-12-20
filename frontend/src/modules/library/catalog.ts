import type { LocationQuery } from 'vue-router'
import type { User } from '@/shared/types/entities'
import type { LibraryItem, LibraryTarget } from './library'

type Owner = Pick<User, 'id' | 'trial' | 'createdAt'>

// 目录链接可以显式选模式，旧单篇深链仍用手稿视图。
export function isCatalogView(query: LocationQuery, preference: boolean) {
  return query.view === 'catalog' || (query.view !== 'split' && !query.item && preference)
}

export function defaultCatalog(owner: Owner | null) {
  return !!owner && (owner.trial === true || Date.parse(owner.createdAt) >= Date.parse('2026-12-17T00:00:00+08:00'))
}

export function catalogPreference(owner: Owner | null, save?: boolean) {
  if (!owner) return false
  try {
    const storage = owner.trial ? sessionStorage : localStorage
    const key = 'mylife.library.' + owner.id + '.mode'
    if (save !== undefined) storage.setItem(key, save ? 'catalog' : 'split')
    const value = storage.getItem(key)
    if (value === 'catalog' || value === 'split') return value === 'catalog'
  } catch { /* 隐私模式下仍可通过当前路由切换。 */ }
  return defaultCatalog(owner)
}

// 日期索引按书页升序排列。每月只需保存一个可定位的日期，不预取其他批次的正文。
export function catalogChapters(dates: string[]) {
  const chapters = new Map<string, { latest: string; days: number; months: Map<string, string> }>()
  for (let i = dates.length - 1; i >= 0; i--) {
    const date = dates[i]
    const year = date.slice(0, 4)
    const month = date.slice(0, 7)
    const chapter = chapters.get(year) ?? { latest: date, days: 0, months: new Map<string, string>() }
    chapter.days++
    if (!chapter.months.has(month)) chapter.months.set(month, date)
    chapters.set(year, chapter)
  }
  return chapters
}

export function groupCatalog(rows: LibraryItem[]) {
  const years = new Map<string, Map<string, Map<string, LibraryItem[]>>>()
  for (const row of rows) {
    const year = row.date.slice(0, 4), month = row.date.slice(0, 7)
    const months = years.get(year) ?? new Map<string, Map<string, LibraryItem[]>>()
    const days = months.get(month) ?? new Map<string, LibraryItem[]>()
    const records = days.get(row.date) ?? []
    records.push(row)
    days.set(row.date, records)
    months.set(month, days)
    years.set(year, months)
  }
  return years
}

export function bookPage(item: LibraryTarget, date: string, back: string, catalog: boolean) {
  return {
    name: 'timeline-day', params: { date },
    query: { focusType: item.type, focusId: item.id, source: catalog ? 'catalog' : 'library', back },
  }
}

export function searchAll(q: string, origin: string) {
  return { name: 'search', query: q ? { q } : {}, state: { libraryOrigin: origin } }
}
