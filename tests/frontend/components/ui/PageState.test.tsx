import { cleanup, render, screen } from '@testing-library/react'
import { afterEach, describe, expect, it } from 'vitest'
import PageState from '../../../../src/frontend/components/ui/PageState'

describe('PageState', () => {
  afterEach(cleanup)

  it('renders empty state with title, description, icon, and action', () => {
    render(
      <PageState
        kind="empty"
        icon={<span>Icon</span>}
        title="Nothing here"
        description="Try another view."
        action={<button type="button">Try again</button>}
      />
    )

    expect(screen.getByRole('heading', { name: 'Nothing here' })).toBeTruthy()
    expect(screen.getByText('Try another view.')).toBeTruthy()
    expect(screen.getByText('Icon')).toBeTruthy()
    expect(screen.getByRole('button', { name: 'Try again' })).toBeTruthy()
  })

  it('renders loading state with polite live status text and no heading', () => {
    render(
      <PageState kind="loading" title="Loading items" description="Fetching your library..." />
    )

    expect(screen.queryByRole('heading')).toBeNull()
    const status = screen.getByText('Fetching your library...')
    expect(status.getAttribute('aria-live')).toBe('polite')
  })

  it('renders error state with title, description, and retry action', () => {
    render(
      <PageState
        kind="error"
        icon={<span>Err</span>}
        title="Unable to load"
        description="Please try again."
        action={<button type="button">Retry</button>}
      />
    )

    expect(screen.getByRole('heading', { name: 'Unable to load' })).toBeTruthy()
    expect(screen.getByText('Please try again.')).toBeTruthy()
    expect(screen.getByRole('button', { name: 'Retry' })).toBeTruthy()
  })
})
