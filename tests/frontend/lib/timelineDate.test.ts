import { expect, it } from 'vitest'
import { formatTimelineGroupDate } from '../../../src/frontend/lib/timelineDate'

it.each([
  ['day', '2026-11-23', 'Monday, November 23, 2026', 'Mon, Nov 23, 2026'],
  ['week', '2026-W47', 'Week 47, 2026', 'Week 47, 2026'],
  ['month', '2026-11', 'November 2026', 'Nov 2026'],
  ['year', '2026', '2026', '2026'],
  ['day', 'Unknown', 'Unknown Date', 'Unknown Date'],
] as const)('formats %s %s at both widths', (groupBy, date, long, short) => {
  expect(formatTimelineGroupDate(date, groupBy, 'long')).toBe(long)
  expect(formatTimelineGroupDate(date, groupBy, 'short')).toBe(short)
})
