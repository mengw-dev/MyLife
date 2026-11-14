import type { JourneyLevel } from '../utils/journeyTime'
export interface JourneyMemory {
  key: string
  level: JourneyLevel
  day: number
  label: string
  title: string
  summary: string
  cover: string | null
  count: number
  status: 'loading' | 'ready' | 'error'
  source: 'profile' | 'entry' | 'empty'
  future: boolean
}
