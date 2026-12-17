import { computed } from 'vue'
import { onBeforeRouteUpdate, useRoute, useRouter, type LocationQuery } from 'vue-router'
import { todayKey } from '@/shared/utils/date'

/** 月度和年度沿用同一个年月；从年度回到月度时保留上次选中的月份。 */
export function readReviewPeriod(query: LocationQuery, today: string) {
  const year = typeof query.year === 'string' && /^[1-9]\d{3}$/.test(query.year)
    ? query.year : today.slice(0, 4)
  const month = typeof query.month === 'string' && /^(0?[1-9]|1[0-2])$/.test(query.month)
    ? query.month.padStart(2, '0') : today.slice(5, 7)
  return year + '-' + month
}

export function useReviewPeriod(level: 'month' | 'year', canSwitch: () => boolean | Promise<boolean>) {
  const route = useRoute()
  const router = useRouter()
  const today = todayKey()
  const selected = computed(() => readReviewPeriod(route.query, today))
  const year = computed(() => Number(selected.value.slice(0, 4)))
  const month = computed(() => Number(selected.value.slice(5)))
  const query = computed(() => ({ year: String(year.value), month: selected.value.slice(5), fromCatalog: route.query.fromCatalog }))

  // 同一页面的查询参数变更不会触发离页守卫，浏览器前进/后退也必须保护编辑。
  onBeforeRouteUpdate(to => {
    const next = readReviewPeriod(to.query, today)
    const same = level === 'year' ? next.slice(0, 4) === selected.value.slice(0, 4) : next === selected.value
    return same || canSwitch()
  })

  function selectPeriod(period: string) {
    if (period === selected.value || !/^[1-9]\d{3}-(0[1-9]|1[0-2])$/.test(period)) return
    void router.replace({
      path: route.path,
      query: { ...route.query, year: period.slice(0, 4), month: period.slice(5) },
      hash: route.hash,
    })
  }

  return { selected, year, month, query, selectPeriod }
}
