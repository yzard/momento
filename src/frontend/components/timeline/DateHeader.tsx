import type { GroupBy } from '../../api/media'
import GlassSurface from '../ui/GlassSurface'

interface DateHeaderProps {
  date: string
  count: number
  groupBy: GroupBy
}

export default function DateHeader({ date, count, groupBy }: DateHeaderProps) {
  const formatDate = (dateStr: string, mode: GroupBy) => {
    if (dateStr === 'Unknown') return 'Unknown Date'

    if (mode === 'year') return dateStr

    if (mode === 'month') {
      const [year, month] = dateStr.split('-')
      if (year && month) {
        const monthName = new Intl.DateTimeFormat('en-US', { month: 'long' }).format(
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
      weekday: 'long',
      year: 'numeric',
      month: 'long',
      day: 'numeric',
    })
  }

  return (
    <GlassSurface
      material="header"
      className="sticky top-[var(--timeline-header-height)] z-sticky mb-2 flex h-14 items-center justify-between gap-4 px-3"
    >
      <h3 className="truncate text-title3 glass-foreground">{formatDate(date, groupBy)}</h3>
      <span className="shrink-0 text-footnote tabular-nums glass-secondary">{count} items</span>
    </GlassSurface>
  )
}
