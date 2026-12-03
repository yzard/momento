import { cleanup, render, screen } from '@testing-library/react'
import { afterEach, expect, it } from 'vitest'
import DateHeader from '../../../../src/frontend/components/timeline/DateHeader'

afterEach(cleanup)

it('places a long date and adjacent item count in the normal heading hierarchy', () => {
  const { rerender } = render(<DateHeader date="2026-11-23" groupBy="day" count={1} />)
  const heading = screen.getByRole('heading', { level: 2, name: 'Monday, November 23, 2026' })
  const header = heading.closest('header')!
  expect(header.hasAttribute('data-timeline-date-header')).toBe(true)
  expect(header.className).not.toMatch(/glass-header|glass-chrome|floating-glass|sticky/)
  expect(heading.nextElementSibling?.textContent).toBe('1 item')
  rerender(<DateHeader date="Unknown" groupBy="day" count={13} />)
  expect(screen.getByRole('heading', { name: 'Unknown Date' })).toBeTruthy()
  expect(screen.getByText('13 items')).toBeTruthy()
  rerender(<DateHeader date="Unknown" groupBy="day" count={1300} />)
  expect(screen.getByText('1,300 items')).toBeTruthy()
})
