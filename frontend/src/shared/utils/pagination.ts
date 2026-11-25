export function readPageNumber(value: unknown, fallback = 1, maximum = 2147483647): number {
  if (typeof value !== 'string' || !/^\d+$/.test(value)) return fallback
  const page = Number(value)
  return page >= 1 && page <= maximum ? page : fallback
}
