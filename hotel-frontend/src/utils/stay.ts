import dayjs from 'dayjs'
import utc from 'dayjs/plugin/utc'
import timezone from 'dayjs/plugin/timezone'

dayjs.extend(utc)
dayjs.extend(timezone)

export const dateAt = (days: number) =>
  dayjs().tz('Asia/Shanghai').add(days, 'day').format('YYYY-MM-DD')

export function disableOutsideWindow(date: Date) {
  const day = dayjs(date).format('YYYY-MM-DD')
  return day < dateAt(0) || day > dateAt(90)
}

export function dateError(start: string, end: string) {
  if (!start || !end || !dayjs(start).isValid() || !dayjs(end).isValid()) return '请选择入住和退房日期'
  if (start < dateAt(0) || end > dateAt(90)) return '请选择今天起 90 天内的日期'
  const count = dayjs(end).diff(dayjs(start), 'day')
  if (count <= 0) return '退房日期必须晚于入住日期'
  return count > 30 ? '单次最多预订 30 晚' : ''
}
