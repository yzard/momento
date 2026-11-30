import { cleanup, fireEvent, render, screen } from '@testing-library/react'
import { afterEach, describe, expect, it, vi } from 'vitest'
import Button from '../../../../src/frontend/components/ui/Button'

describe('Button', () => {
  afterEach(cleanup)

  it('invokes onClick when enabled and ignores clicks when disabled', () => {
    const onClick = vi.fn()
    const { rerender } = render(<Button onClick={onClick}>Save</Button>)

    fireEvent.click(screen.getByRole('button', { name: 'Save' }))
    expect(onClick).toHaveBeenCalledOnce()

    rerender(
      <Button disabled onClick={onClick}>
        Save
      </Button>
    )
    const disabledButton = screen.getByRole('button', { name: 'Save' }) as HTMLButtonElement
    expect(disabledButton.disabled).toBe(true)
    fireEvent.click(disabledButton)
    expect(onClick).toHaveBeenCalledOnce()
  })

  it('sets aria-busy and disables interaction while loading', () => {
    const onClick = vi.fn()
    render(
      <Button loading icon={<span>Icon</span>} onClick={onClick}>
        Uploading
      </Button>
    )

    const button = screen.getByRole('button', { name: 'Uploading' }) as HTMLButtonElement
    expect(button.disabled).toBe(true)
    expect(button.getAttribute('aria-busy')).toBe('true')
    expect(screen.queryByText('Icon')).toBeNull()
    fireEvent.click(button)
    expect(onClick).not.toHaveBeenCalled()
  })

  it('renders leading icon when not loading', () => {
    render(
      <Button variant="glass" icon={<span data-testid="lead-icon" />}>
        Select
      </Button>
    )

    expect(screen.getByTestId('lead-icon')).toBeTruthy()
    expect(screen.getByRole('button', { name: 'Select' })).toBeTruthy()
  })
})
