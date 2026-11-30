import { useState } from 'react'
import { cleanup, fireEvent, render, screen } from '@testing-library/react'
import { afterEach, describe, expect, it, vi } from 'vitest'
import SearchField from '../../../../src/frontend/components/ui/SearchField'

function ControlledSearch({ initial = '' }: { initial?: string }) {
  const [value, setValue] = useState(initial)
  return <SearchField value={value} onChange={setValue} ariaLabel="Search media" />
}

describe('SearchField', () => {
  afterEach(cleanup)

  it('shows a clear button when non-empty and clears the field when clicked', () => {
    render(<ControlledSearch initial="sunset" />)

    const input = screen.getByRole('searchbox', { name: 'Search media' }) as HTMLInputElement
    expect(input.value).toBe('sunset')

    fireEvent.click(screen.getByRole('button', { name: 'Clear search' }))

    expect(input.value).toBe('')
    expect(screen.queryByRole('button', { name: 'Clear search' })).toBeNull()
  })

  it('clears the field and blurs on Escape', () => {
    const onChange = vi.fn()
    render(<SearchField value="mountains" onChange={onChange} ariaLabel="Search media" />)

    const input = screen.getByRole('searchbox', { name: 'Search media' })
    input.focus()
    expect(document.activeElement).toBe(input)

    fireEvent.keyDown(input, { key: 'Escape' })

    expect(onChange).toHaveBeenCalledWith('')
    expect(document.activeElement).not.toBe(input)
  })
})
