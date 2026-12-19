import { api } from './http'
import type { HotelInfo, RoomAvailability, RoomTypeVO, RoomTypeDetailVO, RoomVO } from '@/types'

export function getHotel() {
  return api.get<HotelInfo>('/user/hotel')
}

export function getRoomTypes(
  params: { rentType?: string; sort?: string; checkIn?: string; checkOut?: string } = {}
) {
  return api.get<RoomTypeVO[]>('/user/roomType/list', params)
}

export function getRoomTypeDetail(id: number, checkIn?: string, checkOut?: string) {
  return api.get<RoomTypeDetailVO>(`/user/roomType/detail/${id}`, { checkIn, checkOut })
}

export function getAvailability(roomTypeId: number, checkIn: string, checkOut: string) {
  return api.get<RoomAvailability>('/user/roomType/availability', {
    roomTypeId,
    checkIn,
    checkOut
  })
}

export function getAvailableRooms(roomTypeId: number) {
  return api.get<RoomVO[]>('/user/room/available', { roomTypeId })
}

export function getAvailableRoomsByDate(roomTypeId: number, checkIn: string, checkOut: string) {
  return api.get<RoomVO[]>('/user/room/available/byDate', { roomTypeId, checkIn, checkOut })
}
