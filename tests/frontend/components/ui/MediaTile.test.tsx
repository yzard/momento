import { useAssetFixture } from '../../lib/mediaLoading/browserFixture'
useAssetFixture()
import { cleanup, fireEvent, render, screen } from '@testing-library/react'
import { afterEach, describe, expect, it, vi } from 'vitest'
import MediaTile, { type MediaTileItem } from '../../../../src/frontend/components/ui/MediaTile'

const rawPhoto: MediaTileItem = {
  id: 10,
  originalFilename: 'IMG_001.DNG',
  mediaType: 'image',
  mimeType: 'image/x-adobe-dng',
  durationSeconds: null,
}

const video: MediaTileItem = {
  id: 11,
  originalFilename: 'clip.mp4',
  mediaType: 'video',
  mimeType: 'video/mp4',
  durationSeconds: 75,
}

describe('MediaTile', () => {
  afterEach(cleanup)

  it('uses native lazy loading and scrim-media on format and duration badges', async () => {
    const { rerender } = render(
      <MediaTile
        media={rawPhoto}
        thumbnailUrl="/api/v1/media/10/thumbnail"
        selected={null}
        onActivate={vi.fn()}
        onToggleSelect={null}
      />
    )

    const img = await screen.findByRole('img', { name: 'IMG_001.DNG' })
    expect(img.getAttribute('loading')).toBe('lazy')
    expect(img.getAttribute('decoding')).toBe('async')
    const rawBadge = screen.getByText('RAW')
    expect(rawBadge.className).toContain('scrim-media')

    rerender(
      <MediaTile
        media={video}
        thumbnailUrl="/api/v1/media/11/thumbnail"
        selected={null}
        onActivate={vi.fn()}
        onToggleSelect={null}
      />
    )
    const durationBadge = screen.getByText('1:15')
    expect(durationBadge.className).toContain('scrim-media')
  })

  it('toggles selection instead of activating when in selection mode', () => {
    const onActivate = vi.fn()
    const onToggleSelect = vi.fn()
    render(
      <MediaTile
        media={rawPhoto}
        thumbnailUrl="/api/v1/media/10/thumbnail"
        selected={false}
        onActivate={null}
        onToggleSelect={onToggleSelect}
      />
    )

    const tile = screen.getByRole('button', { name: 'Select IMG_001.DNG' })
    expect(tile.getAttribute('aria-pressed')).toBe('false')
    fireEvent.click(tile)

    expect(onToggleSelect).toHaveBeenCalledOnce()
    expect(onActivate).not.toHaveBeenCalled()
  })

  it('supports independent inspect and select buttons when both handlers are provided', () => {
    const onActivate = vi.fn()
    const onToggleSelect = vi.fn()
    render(
      <MediaTile
        media={rawPhoto}
        thumbnailUrl="/api/v1/media/10/thumbnail"
        selected={false}
        onActivate={onActivate}
        activateLabel="Inspect IMG_001.DNG"
        onToggleSelect={onToggleSelect}
        overlay="2.4 MB · 1920 x 1080"
      />
    )

    expect(screen.getByText('2.4 MB · 1920 x 1080').className).toContain('scrim-media')
    fireEvent.click(screen.getByRole('button', { name: 'Select IMG_001.DNG' }))
    expect(onToggleSelect).toHaveBeenCalledOnce()
    expect(onActivate).not.toHaveBeenCalled()

    fireEvent.click(screen.getByRole('button', { name: 'Inspect IMG_001.DNG' }))
    expect(onActivate).toHaveBeenCalledOnce()
  })

  it('shows a fallback icon placeholder when the thumbnail fails to load', async () => {
    render(
      <MediaTile
        media={rawPhoto}
        thumbnailUrl="/api/v1/media/10/thumbnail"
        selected={null}
        onActivate={vi.fn()}
        onToggleSelect={null}
      />
    )

    fireEvent.error(await screen.findByRole('img', { name: 'IMG_001.DNG' }))
    expect(screen.queryByRole('img', { name: 'IMG_001.DNG' })).toBeNull()
  })
})
