import { cleanup, render } from '@testing-library/react'
import { afterEach, expect, it, vi } from 'vitest'
import TimelineDateCapsule from '../../../../src/frontend/components/timeline/TimelineDateCapsule'

afterEach(() => {
  cleanup()
  vi.unstubAllGlobals()
})

it.each([true, false])('formats the floating date for a wide viewport = %s', (wide) => {
  vi.stubGlobal('matchMedia', () => ({
    matches: wide,
    addEventListener: vi.fn(),
    removeEventListener: vi.fn(),
  }))
  const props = { date: '2026-11-23', groupBy: 'day' as const, isFetching: false }
  const view = render(<TimelineDateCapsule {...props} />)
  const capsule = view.container.firstElementChild!
  const label = wide ? 'Monday, November 23, 2026' : 'Mon, Nov 23, 2026'
  expect(capsule.textContent).toBe(label)
  expect(capsule.classList.contains('floating-glass')).toBe(true)
  expect(capsule.getAttribute('data-floating-size')).toBe('regular')
  expect(capsule.className).toContain('motion-reduce:transition-none')
  expect(capsule.className).not.toContain('max-sm:max-w-')
  view.rerender(<TimelineDateCapsule {...props} isFetching />)
  expect(capsule.className).toContain('max-sm:max-w-[calc(100%-13.5rem)]')
  view.rerender(<TimelineDateCapsule {...props} date={null} />)
  expect(capsule.classList.contains('invisible')).toBe(true)
  expect(capsule.textContent).toBe(label)
})
