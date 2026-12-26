import type { WeatherCode } from '@/shared/types/weather'
import type { EntryType, TimelineDayDetail, TimelineEntrySummary, TimelineDayOverview } from '../types/timeline'
import { MAX_DAY, MIN_DAY, period, type JourneyLevel } from './journeyTime'

interface EditorFields {
  date: string
  title: string
  content: string
  coverMediaId?: string
  dirty: boolean
  uncertain?: boolean
}
export type TimelineEdit = EditorFields & (
  | {
      level: 'day'
      type: EntryType
      id?: string
      originDate?: string
      createdAt?: string
      illustrationId?: string | null
      weatherCode?: WeatherCode | null
      originalWeather?: WeatherCode | null
      originalCover?: string
    }
  | { level: 'month' | 'year' }
)

export function neighboringPeriods(center: number, level: JourneyLevel) {
  const target = period(center, level)
  return [target.start - 1, target.start, target.end]
    .filter(day => day >= MIN_DAY && day <= MAX_DAY)
    .map(day => period(day, level))
}

// Each list is ordered by creation time and id. Two candidates cover removing one edited record.
export function projectEditedDay(
  details: TimelineDayDetail, edit: Extract<TimelineEdit, { level: 'day' }>,
  savedPreview?: TimelineEntrySummary | null,
  saved?: TimelineDayOverview,
): TimelineDayOverview {
  const counts = { ...details.counts }
  const countKey = { diary: 'diaryCount', study: 'studyCount', event: 'eventCount' } as const
  const matches = (row: TimelineEntrySummary) => row.type === edit.type && row.id === edit.id
  const groups = { event: details.events, diary: details.diaries, study: details.studyRecords }
  const candidates = groups[edit.type].filter(row => !matches(row))
  if (edit.id && edit.originDate === details.date) counts[countKey[edit.type]]--
  if (edit.date === details.date) {
    counts[countKey[edit.type]]++
    const original = groups[edit.type].find(matches)
    candidates.push({
      type: edit.type, id: edit.id ?? 'draft', date: edit.date, title: edit.title.trim() || null,
      snippet: edit.content.trim(), coverMediaId: edit.coverMediaId ?? null, stageId: null,
      createdAt: edit.createdAt ?? original?.createdAt ?? '9999', updatedAt: '',
      illustrationId: edit.illustrationId !== undefined ? edit.illustrationId
        : savedPreview && matches(savedPreview) && savedPreview.title === edit.title.trim() ? savedPreview.illustrationId : null,
    })
    candidates.sort((a, b) => a.createdAt.localeCompare(b.createdAt) || a.id.localeCompare(b.id, 'en', { numeric: true }))
  }
  groups[edit.type] = candidates
  // The trial timeline prefers an illustrated diary over the usual event / diary / study precedence.
  const illustrated = savedPreview?.illustrationId
    ? (matches(savedPreview) ? candidates.find(row => row.illustrationId) : savedPreview) : null
  const preview = illustrated ?? groups.event[0] ?? groups.diary[0] ?? groups.study[0] ?? null
  // 只对旧值做一次减计数、对新值做一次加计数。不能仅看摘要首屏，否则后续批次的天气会消失。
  const weatherCounts = { ...saved?.weatherCounts }
  const removed = edit.id && details.date === edit.originDate
  if (edit.type === 'diary') {
    const old = removed && edit.originalWeather
    if (old && weatherCounts[old]) weatherCounts[old]--
    const next = details.date === edit.date && edit.weatherCode
    if (next) weatherCounts[next] = (weatherCounts[next] ?? 0) + 1
  }
  const codes = (Object.keys(weatherCounts) as WeatherCode[]).filter(code => weatherCounts[code])
  const weatherCode = codes.length === 1 ? codes[0] : null
  const originalCover = removed && edit.originalCover === saved?.coverMediaId ? null : saved?.coverMediaId
  const coverMediaId = preview?.coverMediaId || originalCover
    || [...groups.event, ...groups.diary].find(row => row.coverMediaId)?.coverMediaId || null
  return { date: details.date, ...counts, hasRecords: !!preview, preview, weatherCounts, weatherCode, coverMediaId }
}
