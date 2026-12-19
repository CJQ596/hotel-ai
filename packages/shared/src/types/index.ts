export interface ApiResponse<T> {
  code: number
  message: string
  data: T
}

export interface PageResult<T> {
  records: T[]
  total: number
  current: number
  size: number
  pages?: number
}

export interface UserInfo {
  permissions: string[]
  id: number
  phone: string
  username?: string | null
  avatar?: string | null
  status?: number
  passwordSet?: number | null
}

export interface LoginResult {
  accessToken: string
  refreshToken: string
  user: UserInfo
}

export interface HotelInfo {
  id: number
  name: string
  address?: string | null
  phone?: string | null
  coverImage?: string | null
  intro?: string | null
  star?: string | null
  status?: number
}

export interface RoomTypeVO {
  id: number
  hotelId: number
  hotelName: string
  typeName: string
  price: number
  area?: number | null
  bedNum?: number | null
  rentType?: string | null
  coverImage?: string | null
  intro?: string | null
  availableCount?: number
}

export interface DayStock {
  date: string
  total: number
  booked: number
  available: number
}

export interface RoomAvailability {
  roomTypeId: number
  checkIn: string
  checkOut: string
  minAvailable: number
  days: DayStock[]
}

export interface RoomTypeDetailVO extends RoomTypeVO {
  commentCount?: number
  avgScore?: number
  roomNums?: string[]
  days?: DayStock[]
}

export interface RoomVO {
  id: number
  roomTypeId: number
  roomNum: string
  floor?: number | null
  status: number
}

export interface OrderVO {
  hotelName?: string | null
  id: number
  orderNo: string
  userId: number
  phone?: string
  roomTypeId: number
  typeName?: string | null
  roomId?: number | null
  roomNum?: string | null
  rentType?: string | null
  checkIn: string
  checkOut: string
  days: number
  totalPrice: number
  payPrice?: number | null
  orderStatus: number
  orderStatusDesc?: string | null
  payStatus?: number
  payStatusDesc?: string | null
  payTime?: string | null
  cancelTime?: string | null
  createTime?: string | null
}

export interface OrderDetailVO extends OrderVO {
  customerName?: string | null
  customerPhone?: string | null
  checkInTime?: string | null
  payType?: string | null
  transactionId?: string | null
  pointsDeduct?: number | null
}

export interface AdminOrderVO {
  roomNum?: string
  hotelName?: string
  typeName?: string
  id: number
  orderNo: string
  userId: number
  roomTypeId: number
  roomId?: number | null
  rentType?: string | null
  checkIn: string
  checkOut: string
  days: number
  totalPrice: number
  payPrice?: number | null
  orderStatus: number
  payStatus: number
  payTime?: string | null
  cancelTime?: string | null
  createTime?: string | null
  updateTime?: string | null
}

export interface CreateOrderDto {
  roomTypeId: number
  checkIn: string
  checkOut: string
  rentType?: string
}
