import type { GroupBy } from '../../api/media'
import { formatTimelineGroupDate } from '../../lib/timelineDate'

interface DateHeaderProps {
  date: string
  count: number
  groupBy: GroupBy
}

export default function DateHeader({ date, count, groupBy }: DateHeaderProps) {
  return (
    <header data-timeline-date-header className="flex items-baseline gap-2 pb-2 md:pb-2.5">
      <h2 className="min-w-0 truncate text-headline text-foreground md:text-title2 md:font-bold">
        {formatTimelineGroupDate(date, groupBy, 'long')}
      </h2>
      <span className="shrink-0 text-footnote tabular-nums text-muted-foreground">
        {count.toLocaleString('en-US')} {count === 1 ? 'item' : 'items'}
      </span>
    </header>
  )
}
