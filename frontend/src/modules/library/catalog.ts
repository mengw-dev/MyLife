import type { User } from '@/shared/types/entities'
import type { LibraryItem, LibraryTarget } from './library'

type Owner = Pick<User, 'id' | 'trial' | 'createdAt'>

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
