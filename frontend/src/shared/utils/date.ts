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

/** 今天（YYYY-MM-DD） */
export function todayKey(): string {
  return toDateKey(new Date())
}
