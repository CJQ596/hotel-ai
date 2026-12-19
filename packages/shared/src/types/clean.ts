export type Task = {
  id:number
  roomNum:string
  floor:number
  hotelName:string
  cleanerId?:number
  cleanerName?:string
  status:number
  statusDesc:string
  errorDesc?:string
  assignTime?:string
  startTime?:string
  finishTime?:string
  createTime:string
}
export const statuses = ['全部', '待分配', '已分配', '进行中', '已完成', '异常']
