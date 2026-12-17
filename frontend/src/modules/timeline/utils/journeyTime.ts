/** Pure calendar/camera math. One unit is a calendar day, independent of timezone/DST. */
export const DAY_MS = 86_400_000
export const MIN_DAY = Date.UTC(1000, 0, 1) / DAY_MS
export const MAX_DAY = Date.UTC(9999, 11, 31) / DAY_MS
export const MAX_SCALE = 100
export type JourneyLevel = 'year' | 'month' | 'day'
export interface CameraPosition { center: number; scale: number }
export interface JourneyRange {
  firstYear: number
  lastYear: number
  firstMonth: number
  lastMonth: number
  firstDay: number
  lastDay: number
}

// 年月资料可以延伸概览，但不能凭空给正文增加一个有记录的日期。
export function journeyRange(
  today: string,
  firstDate?: string | null,
  lastDate?: string | null,
  firstRecordDate = firstDate,
  lastRecordDate = lastDate,
): JourneyRange {
  const first = dayNumber(firstDate || today)
  const last = calendar(dayNumber(lastDate || today))
  return {
    firstYear: calendar(first).year,
    lastYear: Math.min(9999, last.year + 1),
    firstMonth: period(first, 'month').start,
    lastMonth: Math.min(Date.UTC(last.year, last.month + 1, 1) / DAY_MS, Date.UTC(9999, 11, 1) / DAY_MS),
    firstDay: dayNumber(firstRecordDate || today),
    lastDay: Math.min(MAX_DAY, dayNumber(lastRecordDate || today) + 7),
  }
}

export function levelBounds(range: JourneyRange, level: JourneyLevel) {
  if (level === 'year') return {
    start: Date.UTC(range.firstYear, 0, 1) / DAY_MS,
    end: Date.UTC(range.lastYear, 0, 1) / DAY_MS,
  }
  if (level === 'month') return { start: range.firstMonth, end: range.lastMonth }
  return { start: range.firstDay, end: range.lastDay }
}

// 临时补写点只影响这次浏览，既不写入资料范围也不参与页码计算。
export function includeVisit(range: JourneyRange, day: number, level: JourneyLevel): JourneyRange {
  const { year } = calendar(day)
  const month = period(day, 'month').start
  const date = Math.floor(day)
  return {
    firstYear: Math.min(range.firstYear, year),
    lastYear: Math.max(range.lastYear, year),
    firstMonth: level === 'year' ? range.firstMonth : Math.min(range.firstMonth, month),
    lastMonth: level === 'year' ? range.lastMonth : Math.max(range.lastMonth, month),
    firstDay: level !== 'day' ? range.firstDay : Math.min(range.firstDay, date),
    lastDay: level !== 'day' ? range.lastDay : Math.max(range.lastDay, date),
  }
}

export interface TimeTick { key: string; day: number; level: JourneyLevel; label: string; opacity: number; labelOpacity: number; priority: number }

export function dayNumber(key: string): number {
  if (!/^[1-9]\d{3}-\d{2}-\d{2}$/.test(key)) return NaN
  const [y, m, d] = key.split('-').map(Number)
  const n = Date.UTC(y, m - 1, d) / DAY_MS
  return dateKey(n) === key ? n : NaN
}
export function dateKey(day: number): string {
  return new Date(Math.floor(day) * DAY_MS).toISOString().slice(0, 10)
}
export function calendar(day: number) {
  const date = new Date(Math.floor(day) * DAY_MS)
  return { year: date.getUTCFullYear(), month: date.getUTCMonth() + 1, day: date.getUTCDate() }
}
export const clamp = (value: number, min: number, max: number) => Math.max(min, Math.min(max, value))
// Global overview remains bounded to 200 years; only visible buckets/ticks are constructed.
export const minScale = (width: number) => Math.max(.001, width / (366 * 200))
// 日常滚轮和键盘缩放保留可读的年份间距。全览与历史链接可以更宽，放大时从原比例继续。
export function interactiveScale(current: number, factor: number, width: number) {
  const floor = Math.max(width / (365.25 * 12), 96 / 365.25)
  return clamp(current * factor, Math.min(current, floor), MAX_SCALE)
}

export function constrain(camera: CameraPosition, width: number, range?: JourneyRange): CameraPosition {
  const scale = clamp(camera.scale, minScale(width), MAX_SCALE)
  if (range) {
    // 末年的节点在一月，收住最后一个可见节点，避免越过它后留下整屏空白。
    const { start, end } = levelBounds(range, detailLevel(scale))
    return { scale, center: clamp(camera.center, start, end) }
  }
  const half = width / (2 * scale)
  return { scale, center: clamp(camera.center, MIN_DAY + half, MAX_DAY - half) }
}
export const screenX = (day: number, camera: CameraPosition, width: number) => width / 2 + (day - camera.center) * camera.scale
export const timeAt = (x: number, camera: CameraPosition, width: number) => camera.center + (x - width / 2) / camera.scale
export function anchoredZoom(camera: CameraPosition, scale: number, x: number, width: number, range?: JourneyRange): CameraPosition {
  const next = clamp(scale, minScale(width), MAX_SCALE)
  return constrain({ center: timeAt(x, camera, width) - (x - width / 2) / next, scale: next }, width, range)
}
export function detailLevel(scale: number): JourneyLevel { return scale >= 32 ? 'day' : scale >= 2.5 ? 'month' : 'year' }
// 主动定位必须落到日层，即使窄屏也让普通日期的标签保持可点。
export function cameraForDate(day: number, width: number): CameraPosition {
  return { center: day, scale: clamp(width / 9, 60, 80) }
}
export function period(day: number, level: JourneyLevel) {
  const { year, month } = calendar(clamp(day, MIN_DAY, MAX_DAY))
  const start = level === 'year' ? Date.UTC(year, 0, 1) / DAY_MS : level === 'month' ? Date.UTC(year, month - 1, 1) / DAY_MS : Math.floor(day)
  const end = level === 'year' ? Date.UTC(year + 1, 0, 1) / DAY_MS : level === 'month' ? Date.UTC(year, month, 1) / DAY_MS : start + 1
  return { start, end, key: dateKey(start).slice(0, level === 'year' ? 4 : level === 'month' ? 7 : 10) }
}
// 全览按节点位置取景。首条记录可能在年底，而它的年度节点在年初。
export function overviewCamera(first: number, last: number, width: number): CameraPosition {
  const scale = width / Math.max(420, (last - first + 1) * 1.18)
  function frame(level: JourneyLevel, limit: number) {
    const start = period(first, level).start
    const end = period(last, level).start
    const margin = Math.min(82, width * .16)
    return {
      center: (start + end) / 2,
      scale: Math.min(limit, (width - 2 * margin) / Math.max(1, end - start)),
    }
  }
  const level = detailLevel(scale)
  const camera = frame(level, scale)
  // 两侧留白可能让月份视图退到年度视图，此时重新对齐年度节点。
  return detailLevel(camera.scale) === level ? camera : frame('year', camera.scale)
}

/** Frame the clicked calendar period with half a tick of breathing room at either end. */
export function insidePeriod(day: number, level: 'year' | 'month', width: number): CameraPosition {
  const { start, end } = period(day, level)
  const lastTick = level === 'year' ? period(end - 1, 'month').start : end - 1
  return {
    center: (start + lastTick) / 2,
    scale: level === 'year' ? Math.max(2.8, width / (end - start)) : Math.max(80, width / (end - start)),
  }
}

export function cameraForRoutePeriod(year: unknown, month: unknown, legacyDay: number, width: number, range?: JourneyRange) {
  if (typeof year !== 'string' || !/^[1-9]\d{3}$/.test(year)) return null
  const hasMonth = month !== undefined && month !== ''
  if (hasMonth && (typeof month !== 'string' || !/^(0?[1-9]|1[0-2])$/.test(month))) return null

  const monthKey = hasMonth ? String(month).padStart(2, '0') : '01'
  const start = dayNumber(year + '-' + monthKey + '-01')
  const frame = insidePeriod(start, hasMonth ? 'month' : 'year', width)
  if (Number.isFinite(legacyDay)) return { ...frame, center: legacyDay }
  // 打开月份或年份时，优先给该段已有的刻度取景，不因月中或年中这个默认焦点人为扩大首尾。
  if (range) {
    const { start: first, end: last } = levelBounds(range, hasMonth ? 'day' : 'month')
    const { end } = period(start, hasMonth ? 'month' : 'year')
    if (first < end && last >= start) return constrain(frame, width, range)
  }
  return frame
}

export const smooth = (a: number, b: number, x: number) => { const t = clamp((x - a) / (b - a), 0, 1); return t * t * (3 - 2 * t) }
/** Visible ticks only; blending happens in one coordinate system, never by replacing scenes. */
export function visibleTicks(camera: CameraPosition, width: number, range?: JourneyRange): TimeTick[] {
  const bounds = range && levelBounds(range, detailLevel(camera.scale))
  const left = Math.max(timeAt(-140, camera, width), bounds?.start ?? MIN_DAY)
  const right = Math.min(timeAt(width + 140, camera, width), bounds?.end ?? MAX_DAY)
  const first = calendar(left), last = calendar(right), ticks: TimeTick[] = []
  const monthAlpha = smooth(48, 96, camera.scale * 30)
  const dayAlpha = smooth(12, 36, camera.scale)
  const yearAlpha = 1 - smooth(1.4, 3.2, camera.scale)
  for (let y = first.year; y <= last.year; y++) {
    const tier = y % 20 === 0 ? 20 : y % 10 === 0 ? 10 : y % 5 === 0 ? 5 : 1
    const density = smooth(48, 94, camera.scale * 365 * tier)
    ticks.push({ key: String(y), day: Date.UTC(y, 0, 1) / DAY_MS, level: 'year', label: `${y} 年`, opacity: yearAlpha, labelOpacity: yearAlpha * density, priority: tier })
    if (monthAlpha > 0) for (let m = 1; m <= 12; m++) {
      const day = Date.UTC(y, m - 1, 1) / DAY_MS
      if (day >= left - 32 && day <= right) ticks.push({ key: `${y}-${String(m).padStart(2, '0')}`, day, level: 'month', label: `${m} 月`, opacity: monthAlpha * (1 - dayAlpha * .72), labelOpacity: monthAlpha * (1 - dayAlpha * .72), priority: 2 })
    }
  }
  if (dayAlpha > 0) for (let day = Math.ceil(left); day <= right; day++) {
    const c = calendar(day)
    const major = c.day === 1 || c.day % 5 === 0
    const density = major ? smooth(12, 26, camera.scale) : smooth(48, 72, camera.scale)
    const label = `${c.day} 日`
    ticks.push({ key: dateKey(day), day, level: 'day', label, opacity: dayAlpha, labelOpacity: dayAlpha * density, priority: c.day === 1 ? 4 : major ? 3 : 1 })
  }
  if (!range) return ticks
  return ticks.filter(tick => {
    const { start, end } = levelBounds(range, tick.level)
    return tick.day >= start && tick.day <= end
  })
}

export interface TickLabel extends TimeTick { x: number; y: number; width: number; height: number; fontSize: number }
/** Label lanes never depend on the active interaction level. Fade into available space. */
export function layoutLabels(ticks: TimeTick[], camera: CameraPosition, width: number, height: number,
  measure: (text: string, fontSize: number) => number, verticalOffset = 0): TickLabel[] {
  const placed: TickLabel[] = []
  for (const tick of [...ticks].sort((a, b) => b.priority - a.priority || a.day - b.day)) {
    if (tick.labelOpacity <= .001) continue
    const fontSize = tick.level === 'year'
      ? clamp(camera.scale * 365 * .19, 18, 28)
      : tick.level === 'month' ? 20 : 17
    const lane = tick.level === 'year' ? -62 : tick.level === 'month' ? 46 : -38
    const label: TickLabel = { ...tick, x: screenX(tick.day, camera, width), y: pathY(tick.day, camera.scale, height) + verticalOffset + lane,
      width: measure(tick.label, fontSize), height: fontSize * 1.3, fontSize }
    if (label.x - label.width / 2 < 8 || label.x + label.width / 2 > width - 8) continue
    for (const other of placed) {
      if (Math.abs(label.y - other.y) < (label.height + other.height) / 2 + 6) {
        const clearance = Math.abs(label.x - other.x) - (label.width + other.width) / 2
        label.labelOpacity *= smooth(2, 16, clearance)
      }
    }
    if (label.labelOpacity > .001) placed.push(label)
  }
  return placed
}

export function viewportCaption(camera: CameraPosition, width: number): string {
  const a = calendar(clamp(timeAt(24, camera, width), MIN_DAY, MAX_DAY))
  const b = calendar(clamp(timeAt(width - 24, camera, width), MIN_DAY, MAX_DAY))
  if (camera.scale < 2.5) return a.year === b.year ? `${a.year} 年` : `${a.year}—${b.year} 年`
  if (a.year === b.year && a.month === b.month) return `${a.year} 年 ${a.month} 月`
  if (a.year === b.year) return `${a.year} 年 ${a.month}—${b.month} 月`
  return `${a.year} 年 ${a.month} 月 — ${b.year} 年 ${b.month} 月`
}
export function pathY(day: number, scale: number, height: number) {
  // 缩远时用长波替代逐年起伏，避免折线采样跨过多个波峰。节点、路径、文字共享同一高度。
  const annual = smooth(.12, .42, scale)
  const decade = smooth(.025, .12, scale)
  const broadWave = Math.sin(day / 5200) * (1 - decade) + Math.sin(day / 660) * decade
  const wave = broadWave * (1 - annual) + Math.sin(day / 170) * annual
  return height * .48 + wave * 24 + Math.sin(day / 17) * 18 * smooth(1, 5, scale)
    + Math.sin(day / 2.5) * 10 * smooth(18, 50, scale)
}
