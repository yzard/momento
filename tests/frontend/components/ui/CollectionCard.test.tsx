import { cleanup, fireEvent, render, screen } from '@testing-library/react'
import { MemoryRouter } from 'react-router-dom'
import { afterEach, describe, expect, it, vi } from 'vitest'
import { useAssetFixture } from '../../lib/mediaLoading/browserFixture'
import CollectionCard from '../../../../src/frontend/components/ui/CollectionCard'

useAssetFixture()
describe('CollectionCard', () => {
  afterEach(cleanup)

  it('renders a four-image collage with title, count badge on scrim-media, and activation', () => {
    const onActivate = vi.fn()
    const onDelete = vi.fn()
    render(
      <CollectionCard
        title="Trip"
        subtitle={null}
        count={4}
        countText="4 memories"
        coverUrl="first-cover"
        coverUrls={['first-cover', 'second-cover', 'third-cover', 'fourth-cover']}
        aspect="square"
        ariaLabel="Trip, 4 memories"
        onActivate={onActivate}
        trailingAction={
          <button type="button" onClick={onDelete} aria-label="Delete Trip">
            Delete
          </button>
        }
      />
    )

    const card = screen.getByRole('button', { name: 'Trip, 4 memories' })
    expect(card.querySelectorAll('img')).toHaveLength(4)
    const badge = screen.getByText('4 memories')
    expect(badge.className).toContain('scrim-media')
    fireEvent.click(card)
    expect(onActivate).toHaveBeenCalledOnce()

    fireEvent.click(screen.getByRole('button', { name: 'Delete Trip' }))
    expect(onDelete).toHaveBeenCalledOnce()
  })

  it('renders a link card with title, subtitle, and toggleable selection mark', () => {
    const onToggle = vi.fn()
    render(
      <MemoryRouter>
        <CollectionCard
          title="Paris"
          subtitle="France"
          count={8}
          coverUrl="/api/v1/places/paris/thumbnail"
          aspect="landscape"
          to="/places/paris"
          ariaLabel="Paris, France, 8 media"
          selected={false}
          onToggleSelect={onToggle}
          selectLabel="Select Paris"
        />
      </MemoryRouter>
    )

    expect(screen.getByRole('link', { name: 'Paris, France, 8 media' })).toBeTruthy()
    expect(screen.getByText('Paris')).toBeTruthy()
    expect(screen.getByText('France')).toBeTruthy()
    expect(screen.getByText('8').className).toContain('scrim-media')

    fireEvent.click(screen.getByRole('button', { name: 'Select Paris' }))
    expect(onToggle).toHaveBeenCalledOnce()
  })

  it('renders without a scrim when no cover image is provided', () => {
    render(
      <CollectionCard
        title="Empty album"
        subtitle={null}
        count={0}
        coverUrl={null}
        aspect="square"
        onActivate={vi.fn()}
      />
    )

    expect(screen.getByText('Empty album')).toBeTruthy()
    expect(screen.getByText('0')).toBeTruthy()
    expect(document.querySelector('img')).toBeNull()
  })
})
