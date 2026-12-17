import { mediaThumbnailUrl, trialIllustrationUrl } from '@/shared/utils/media'
import { todayKey } from '@/shared/utils/date'
import { calendar, period, type JourneyLevel } from './journeyTime'
import type { JourneyMemory } from '../types/journey'
import type { TimelineDayOverview, TimelineMonthOverview, TimelinePeriodOverview, TimelineYearOverview } from '../types/timeline'

export function buildJourneyMemory(
  day: number, level: JourneyLevel, status: JourneyMemory['status'],
  row?: TimelinePeriodOverview, error?: string,
): JourneyMemory {
  const p = period(day, level)
  const { year, month } = calendar(p.start)
  const profile = level === 'year' ? row as TimelineYearOverview | undefined : undefined
  const monthly = level === 'month' ? row as TimelineMonthOverview | undefined : undefined
  const monthTitle = monthly?.title
  const monthCoverMediaId = monthly?.coverMediaId
  const monthHasSummary = monthly?.hasSummary
  const preview = row?.preview
  const hasMonthProfile = !!(monthTitle || monthCoverMediaId || monthHasSummary)
  const hasYearProfile = !!(profile?.title || profile?.summary || profile?.coverMediaId)
  const entryTitle = preview?.title || (level === 'day' ? preview?.snippet?.trim().split(/[。！？!?\n]/u)[0] : undefined)
  const periodTitle = level === 'month'
    ? monthTitle || (hasMonthProfile ? '本月回顾' : preview ? '本月概况' : '这个月还没有记录')
    : profile?.title || entryTitle || (hasYearProfile ? '年度回顾' : preview ? '这一段的记录'
      : level === 'day' ? '这一天还没有记录' : '这一年还没有记录')
  const yearCover = profile?.coverMediaId ? mediaThumbnailUrl(profile.coverMediaId) : trialIllustrationUrl(profile?.illustrationId, 'small')
  const entryCover = preview?.coverMediaId ? mediaThumbnailUrl(preview.coverMediaId) : trialIllustrationUrl(preview?.illustrationId, 'small')
  const monthCover = monthCoverMediaId ? mediaThumbnailUrl(monthCoverMediaId) : null
  const representative = level === 'day' ? (row as TimelineDayOverview | undefined)?.coverMediaId : null
  const cover = representative ? mediaThumbnailUrl(representative) : yearCover ?? monthCover ?? entryCover
  return {
    entry: hasYearProfile ? undefined : preview ?? undefined,
    key: p.key, day: p.start, level, status,
    label: level === 'year' ? `${year} 年` : level === 'month' ? `${year} 年 ${month} 月` : `${year} 年 ${month} 月 ${calendar(p.start).day} 日`,
    title: status === 'loading' ? '正在找回这段回忆…' : status === 'error' ? '这段回忆暂时未能打开' : periodTitle,
    summary: status === 'error' ? error || '请稍后重试' : profile?.summary || preview?.snippet || (status === 'ready' ? '这里还没有留下记录。' : '时间刻度已展开，记录正在加载。'),
    cover,
    weatherCode: level === 'day' ? (row as TimelineDayOverview | undefined)?.weatherCode : undefined,
    kinds: row ? [
      { type: 'diary' as const, count: row.diaryCount },
      { type: 'study' as const, count: row.studyCount },
      { type: 'event' as const, count: row.eventCount },
    ].filter(kind => kind.count > 0) : [],
    eventCount: row?.eventCount || 0,
    count: row ? row.diaryCount + row.studyCount + row.eventCount : 0,
    source: hasYearProfile || hasMonthProfile ? 'profile' : preview ? 'entry' : 'empty',
    future: p.key > todayKey().slice(0, p.key.length),
  }
}
