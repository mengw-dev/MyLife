/** 日期工具：与后端契约一致，业务日期一律 YYYY-MM-DD */

const pad = (n: number) => String(n).padStart(2, '0')

/** Date → YYYY-MM-DD（本地时区） */
export function toDateKey(date: Date): string {
  return `${date.getFullYear()}-${pad(date.getMonth() + 1)}-${pad(date.getDate())}`
}

/** YYYY-MM-DD → Date（本地时区 00:00） */
export function parseDateKey(key: string): Date {
  const [y, m, d] = key.split('-').map(Number)
  return new Date(y, m - 1, d)
}

export function validDateKey(key: string): boolean {
  return /^[1-9]\d{3}-\d{2}-\d{2}$/.test(key) && toDateKey(parseDateKey(key)) === key
}

// 与服务端时间线的“今天”一致；用户填写的日历日期仍经 parseDateKey / toDateKey 原样往返。
const timeZone = 'Asia/Shanghai'
const dayFormat = new Intl.DateTimeFormat('sv-SE', {
  timeZone, year: 'numeric', month: '2-digit', day: '2-digit',
})
const timeFormat = new Intl.DateTimeFormat('zh-CN', {
  timeZone, dateStyle: 'medium', timeStyle: 'short',
})
const clockFormat = new Intl.DateTimeFormat('zh-CN', {
  timeZone, hourCycle: 'h23', hour: '2-digit', minute: '2-digit',
})

function utcInstant(value: string) {
  // 旧记录可能省略 UTC 后缀；不能因此按浏览器本地时区解释。
  return new Date(/Z$|[+-]\d\d:\d\d$/i.test(value) ? value : value + 'Z')
}

export function todayKey(now = new Date()): string {
  return dayFormat.format(now)
}

export function timestampDate(value: string): string {
  const date = utcInstant(value)
  return Number.isNaN(date.valueOf()) ? '—' : dayFormat.format(date)
}

export function displayTimestamp(value: string, compact = false): string {
  const date = utcInstant(value)
  if (Number.isNaN(date.valueOf())) return '—'
  return compact ? dayFormat.format(date) + ' ' + clockFormat.format(date) : timeFormat.format(date)
}
