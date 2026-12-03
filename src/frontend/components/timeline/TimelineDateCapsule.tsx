import { useLayoutEffect, useRef } from 'react'
import type { GroupBy } from '../../api/media'
import { useMediaQuery } from '../../hooks/useMediaQuery'
import { formatTimelineGroupDate } from '../../lib/timelineDate'
import { cn } from '../../lib/utils'
import { FloatingSurface } from '../ui/FloatingGlass'

interface TimelineDateCapsuleProps {
  date: string | null
  groupBy: GroupBy
  isFetching: boolean
}

export default function TimelineDateCapsule({
  date,
  groupBy,
  isFetching,
}: TimelineDateCapsuleProps) {
  const wide = useMediaQuery('(min-width: 640px)')
  const label = date && formatTimelineGroupDate(date, groupBy, wide ? 'long' : 'short')
  const lastLabel = useRef('')
  useLayoutEffect(() => {
    if (label) lastLabel.current = label
  }, [label])

  return (
    <FloatingSurface
      size="regular"
      shape="capsule"
      data-timeline-date-capsule
      aria-hidden="true"
      className={cn(
        'pointer-events-none absolute left-4 top-2 flex max-w-[calc(100%-2rem)] items-center px-4 sm:left-6 md:left-8 xl:left-10',
        'transition-[opacity,visibility] duration-quick ease-standard motion-reduce:transition-none',
        date ? 'visible opacity-100' : 'invisible opacity-0',
        isFetching && 'max-sm:max-w-[calc(100%-13.5rem)]'
      )}
    >
      <span className="truncate text-[15px] font-semibold leading-5">
        {label ?? lastLabel.current}
      </span>
    </FloatingSurface>
  )
}
