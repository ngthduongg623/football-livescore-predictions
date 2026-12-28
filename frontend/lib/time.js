export function localDay(date = new Date()) {
  return [
    date.getFullYear(),
    String(date.getMonth() + 1).padStart(2, '0'),
    String(date.getDate()).padStart(2, '0'),
  ].join('-')
}

export function shift(day, distance) {
  const date = new Date(day + 'T12:00:00')
  date.setDate(date.getDate() + distance)
  return localDay(date)
}

export function time(value) {
  return new Date(value).toLocaleTimeString('vi-VN', {
    hour: '2-digit',
    minute: '2-digit',
    hourCycle: 'h23',
  })
}
