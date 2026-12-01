import { MAX_DAY, MIN_DAY, type CameraPosition } from '../utils/journeyTime'

export type JourneyStartPreference =
  | { mode: 'continue' | 'recent' }
  | { mode: 'year'; year: number }

function accountStorage(trial?: boolean): Storage {
  return trial ? sessionStorage : localStorage
}

export function isValidJourneyStartYear(value: number) {
  return Number.isInteger(value) && value >= 1000 && value <= 9999
}

export function readJourneyStartPreference(userId: string, trial?: boolean): JourneyStartPreference {
  try {
    const saved = JSON.parse(accountStorage(trial).getItem('mylife.journeyStart.' + userId) || 'null')
    if (saved?.mode === 'recent') return { mode: 'recent' }
    if (saved?.mode === 'year' && isValidJourneyStartYear(saved.year)) return { mode: 'year', year: saved.year }
  } catch { /* The browser may restrict storage. */ }
  return { mode: 'continue' }
}

export function saveJourneyStartPreference(userId: string, trial: boolean | undefined, preference: JourneyStartPreference) {
  try {
    accountStorage(trial).setItem('mylife.journeyStart.' + userId, JSON.stringify(preference))
    return true
  } catch {
    return false
  }
}

export function readJourneyCamera(userId: string, trial?: boolean): CameraPosition | undefined {
  const key = 'mylife.camera.' + userId
  try {
    const storage = accountStorage(trial)
    const saved = JSON.parse(storage.getItem(key) ?? sessionStorage.getItem(key) ?? 'null')
    if (saved && Number.isFinite(saved.center) && saved.center >= MIN_DAY && saved.center <= MAX_DAY
      && Number.isFinite(saved.scale) && saved.scale > 0) return { center: saved.center, scale: saved.scale }
  } catch { /* A missing or invalid camera falls back to the usual landing position. */ }
}

export function saveJourneyCamera(userId: string, trial: boolean | undefined, camera: CameraPosition) {
  try { accountStorage(trial).setItem('mylife.camera.' + userId, JSON.stringify(camera)) }
  catch { /* The current address still holds the position. */ }
}
