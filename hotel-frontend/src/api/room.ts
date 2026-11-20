import { api } from './http'
import type { HotelInfo, RoomTypeVO, RoomTypeDetailVO, RoomVO } from '@/types'

export function getHotel() {
  return api.get<HotelInfo>('/user/hotel')
}

export function getRoomTypes(params: { rentType?: string; sort?: string } = {}) {
  return api.get<RoomTypeVO[]>('/user/roomType/list', params)
}

export function getRoomTypeDetail(id: number) {
  return api.get<RoomTypeDetailVO>(`/user/roomType/detail/${id}`)
}

export function getAvailableRooms(roomTypeId: number) {
  return api.get<RoomVO[]>('/user/room/available', { roomTypeId })
}
