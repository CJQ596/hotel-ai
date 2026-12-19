import { api } from '@/api/http'
import type { AdminOrderVO, PageResult } from '@/types'

export function getAdminOrders(params: {
  pageNum: number
  pageSize: number
  checkInStart?: string
  checkInEnd?: string
  status?: number
  orderNo?: string
}) {
  return api.get<PageResult<AdminOrderVO>>('/admin/roomOrder/page', params)
}

export interface Guest {
  name: string
  phone: string
  idCard: string
}

export function adminCheckIn(id: number, guests: Guest[]) {
  return api.post<void>(`/admin/roomOrder/checkIn/${id}`, undefined, guests)
}

export function adminFinish(id: number) {
  return api.post<void>(`/admin/roomOrder/finish/${id}`)
}

export function adminCancel(id: number) {
  return api.post<void>(`/admin/roomOrder/cancel/${id}`)
}
