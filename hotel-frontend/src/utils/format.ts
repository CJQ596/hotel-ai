export function formatMoney(value?: number | null) {
  if (value === null || value === undefined) return '-'
  return `¥${Number(value).toFixed(2)}`
}

export type TagType = 'success' | 'warning' | 'info' | 'danger' | 'primary'

export const ORDER_STATUS: Record<number, { label: string; type: TagType }> = {
  1: { label: '待支付', type: 'warning' },
  2: { label: '已支付待确认', type: 'primary' },
  3: { label: '已确认', type: 'primary' },
  4: { label: '入住中', type: 'success' },
  5: { label: '已完成', type: 'success' },
  6: { label: '已取消', type: 'info' },
  7: { label: '已退款', type: 'danger' }
}

export function orderStatusLabel(code?: number | null) {
  if (code === null || code === undefined) return '未知'
  return ORDER_STATUS[code]?.label ?? '未知'
}

export function orderStatusType(code?: number | null): TagType {
  if (code === null || code === undefined) return 'info'
  return ORDER_STATUS[code]?.type ?? 'info'
}
