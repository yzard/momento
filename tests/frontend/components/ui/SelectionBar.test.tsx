import { cleanup, fireEvent, render, screen } from '@testing-library/react'
import { afterEach, describe, expect, it, vi } from 'vitest'
import SelectionBar from '../../../../src/frontend/components/ui/SelectionBar'

describe('SelectionBar', () => {
  afterEach(cleanup)

  it('disables actions when configured and disables Clear at zero selected', () => {
    render(
      <SelectionBar
        selectedCount={0}
        isProcessing={false}
        actions={[
          { label: 'Add to album', icon: <span>+</span>, onClick: vi.fn(), disabled: true },
          {
            label: 'Move to Trash',
            icon: <span>x</span>,
            onClick: vi.fn(),
            destructive: true,
            disabled: true,
          },
        ]}
        onClear={vi.fn()}
        onDone={vi.fn()}
      />
    )

    expect(
      (screen.getByRole('button', { name: 'Add to album' }) as HTMLButtonElement).disabled
    ).toBe(true)
    expect(
      (screen.getByRole('button', { name: 'Move to Trash' }) as HTMLButtonElement).disabled
    ).toBe(true)
    expect((screen.getByRole('button', { name: 'Clear' }) as HTMLButtonElement).disabled).toBe(true)
  })

  it('exposes the actions for the current view and finishes selection', () => {
    const addToAlbum = vi.fn()
    const clear = vi.fn()
    const finishSelection = vi.fn()
    render(
      <SelectionBar
        selectedCount={3}
        isProcessing={false}
        actions={[
          { label: 'Add to album', icon: <span>+</span>, onClick: addToAlbum },
          { label: 'Move to Trash', icon: <span>x</span>, onClick: vi.fn(), destructive: true },
        ]}
        onClear={clear}
        onDone={finishSelection}
      />
    )

    expect(screen.getByText('3 selected')).toBeTruthy()
    fireEvent.click(screen.getByRole('button', { name: 'Add to album' }))
    fireEvent.click(screen.getByRole('button', { name: 'Clear' }))
    fireEvent.click(screen.getByRole('button', { name: 'Finish selecting media' }))

    expect(addToAlbum).toHaveBeenCalledOnce()
    expect(clear).toHaveBeenCalledOnce()
    expect(finishSelection).toHaveBeenCalledOnce()
    expect(screen.queryByRole('button', { name: 'Remove from album' })).toBeNull()
  })
})
