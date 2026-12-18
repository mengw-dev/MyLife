import type { LocationQuery } from 'vue-router'
import { validDateKey } from '@/shared/utils/date'

export function readScope({ from, to, stageId }: LocationQuery) {
  return {
    from: typeof from === 'string' && validDateKey(from) ? from : undefined,
    to: typeof to === 'string' && validDateKey(to) ? to : undefined,
    stageId: typeof stageId === 'string' && /^[1-9]\d{0,18}$/.test(stageId) ? stageId : undefined,
  }
}
export type SearchScope = Partial<ReturnType<typeof readScope>>
