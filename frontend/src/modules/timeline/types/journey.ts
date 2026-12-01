import type { JourneyLevel } from '../utils/journeyTime'
import type { TimelineEntrySummary } from './timeline'
export interface JourneyMemory {
  entry?: TimelineEntrySummary
  key: string
  level: JourneyLevel
  day: number
  label: string
  title: string
  monthTitle?: string
  summary: string
  cover: string | null
  kinds: { type: TimelineEntrySummary['type']; count: number }[]
  eventCount: number
  count: number
  status: 'loading' | 'ready' | 'error'
  source: 'profile' | 'entry' | 'empty'
  future: boolean
}
