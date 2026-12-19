import { api } from './http'
import type { CreateOrderDto, OrderDetailVO, OrderVO, PageResult } from '@/types'

export function createOrder(dto: CreateOrderDto) {
  return api.post<string>('/user/order/create', undefined, dto)
}

export function getMyOrders(params: {
  pageNum: number
  pageSize: number
  orderStatus?: number
}) {
  return api.get<PageResult<OrderVO>>('/user/order/page', params)
}

export function getOrderDetail(id: number) {
  return api.get<OrderDetailVO>(`/user/order/detail/${id}`)
}

export function payOrder(id: number) {
  return api.post<void>(`/user/order/pay/${id}`)
}

export function cancelOrder(id: number) {
  return api.post<void>(`/user/order/cancel/${id}`)
}
