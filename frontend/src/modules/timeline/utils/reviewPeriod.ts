// 用已有搜索按日期浏览，不复制正文、不改变记录库原查询。
export function periodRecordSearch(year: number, month?: number) {
  const start = String(month ?? 1).padStart(2, '0')
  const end = String(month ?? 12).padStart(2, '0')
  const lastDay = month ? new Date(Date.UTC(year, month, 0)).getUTCDate() : 31
  return { name: 'search', query: { from: `${year}-${start}-01`, to: `${year}-${end}-${lastDay}` } }
}
