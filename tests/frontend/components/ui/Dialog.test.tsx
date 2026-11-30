import { useState } from 'react'
import { cleanup, fireEvent, render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { afterEach, describe, expect, it, vi } from 'vitest'
import Dialog from '../../../../src/frontend/components/ui/Dialog'

function DialogHarness({ onClose }: { onClose: () => void }) {
  const [open, setOpen] = useState(false)
  return (
    <div>
      <button type="button" onClick={() => setOpen(true)}>
        Open modal
      </button>
      <Dialog
        open={open}
        title="Confirm action"
        description="This will apply changes."
        onClose={() => {
          setOpen(false)
          onClose()
        }}
        footer={
          <>
            <button type="button" onClick={() => setOpen(false)}>
              Cancel
            </button>
            <button type="button">Confirm</button>
          </>
        }
      />
    </div>
  )
}

describe('Dialog', () => {
  afterEach(cleanup)

  it('closes on Escape and returns focus to the triggering element', async () => {
    const user = userEvent.setup()
    const onClose = vi.fn()
    render(<DialogHarness onClose={onClose} />)

    const trigger = screen.getByRole('button', { name: 'Open modal' })
    trigger.focus()
    await user.click(trigger)

    expect(screen.getByRole('dialog', { name: 'Confirm action' })).toBeTruthy()
    expect(document.activeElement).not.toBe(trigger)

    fireEvent.keyDown(window, { key: 'Escape' })

    expect(onClose).toHaveBeenCalledOnce()
    expect(screen.queryByRole('dialog')).toBeNull()
    expect(document.activeElement).toBe(trigger)
  })

  it('ignores Escape when closeDisabled is true', () => {
    const onClose = vi.fn()
    render(
      <Dialog title="Busy" closeDisabled onClose={onClose}>
        <p>Working</p>
      </Dialog>
    )

    fireEvent.keyDown(window, { key: 'Escape' })
    expect(onClose).not.toHaveBeenCalled()
  })
})
