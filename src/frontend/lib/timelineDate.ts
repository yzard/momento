import type { GroupBy } from '../api/media'

export function formatTimelineGroupDate(
  dateStr: string,
  mode: GroupBy,
  width: 'long' | 'short'
): string {
  if (dateStr === 'Unknown') return 'Unknown Date'

  if (mode === 'year') return dateStr

  if (mode === 'month') {
    const [year, month] = dateStr.split('-')
    if (year && month) {
      const monthName = new Intl.DateTimeFormat('en-US', { month: width }).format(
        new Date(Number(year), Number(month) - 1, 1)
      )
      return `${monthName} ${year}`
    }
  }

  if (mode === 'week') {
    const [year, weekPart] = dateStr.split('-')
    if (year && weekPart) {
      return `Week ${weekPart.replace('W', '')}, ${year}`
    }
  }

  const [year, month, day] = dateStr.split('-')
  if (!year || !month || !day) return dateStr
  return new Date(Number(year), Number(month) - 1, Number(day)).toLocaleDateString('en-US', {
    weekday: width,
    year: 'numeric',
    month: width,
    day: 'numeric',
  })
}
