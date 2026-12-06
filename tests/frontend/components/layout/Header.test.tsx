import { cleanup, fireEvent, render, screen } from '@testing-library/react'
import { afterEach, describe, expect, it, vi } from 'vitest'

import Header from '../../../../src/frontend/components/layout/Header'

afterEach(() => {
  cleanup()
  vi.clearAllMocks()
})

describe('Header', () => {
  it('keeps only the mobile navigation control', () => {
    const open = vi.fn()
    render(<Header onMenuClick={open} />)

    const button = screen.getByRole('button', { name: 'Open navigation' })
    expect(button.dataset.floatingSize).toBe('regular')
    fireEvent.click(button)
    expect(open).toHaveBeenCalledOnce()
    expect(screen.queryByText(/Welcome back/)).toBeNull()
    expect(screen.queryByRole('button', { name: 'Notifications' })).toBeNull()
    expect(screen.queryByRole('button', { name: 'Open account settings' })).toBeNull()
    expect(screen.queryByRole('button', { name: /logout|sign out/i })).toBeNull()
  })
})
