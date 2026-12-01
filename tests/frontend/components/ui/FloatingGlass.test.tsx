import { cleanup, fireEvent, render, screen } from '@testing-library/react'
import { afterEach, expect, it } from 'vitest'
import {
  FloatingButton,
  FloatingGroup,
  FloatingGroupItem,
  FloatingStatus,
} from '../../../../src/frontend/components/ui/FloatingGlass'

// @ts-expect-error Icon-only controls require an accessible name.
const unlabeled = <FloatingButton size="regular" icon={<svg />} />
void unlabeled

afterEach(cleanup)
it.each([
  ['regular', 44],
  ['large', 48],
  ['compact', 36],
] as const)('sizes the %s control', (size, height) => {
  render(<FloatingButton size={size} aria-label="Open" icon={<svg />} disabled />)
  const button = screen.getByRole<HTMLButtonElement>('button', { name: 'Open' })
  expect(button.style.height).toBe(height + 'px')
  expect(button.style.width).toBe(height + 'px')
  const extension = parseInt(button.style.getPropertyValue('--hit-extension'))
  expect(height - 2 * extension).toBeGreaterThanOrEqual(44)
  expect(button.disabled).toBe(true)
})

it('moves focus between enabled toolbar actions', () => {
  render(
    <>
      <FloatingGroup size="large" aria-label="Edit">
        <FloatingGroupItem label="First" showLabel="always" />
        <FloatingGroupItem label="Disabled" showLabel="always" disabled />
        <FloatingGroupItem label="Last" showLabel="always" />
      </FloatingGroup>
      <FloatingStatus>Busy</FloatingStatus>
    </>
  )
  const first = screen.getByRole('button', { name: 'First' })
  first.focus()
  fireEvent.keyDown(first, { key: 'ArrowRight' })
  expect(screen.getByRole('button', { name: 'Last' })).toBe(document.activeElement)
  expect(first.tabIndex).toBe(-1)
  expect(screen.getByRole('status').textContent).toBe('Busy')
})
