import { useAssetFixture } from '../../lib/mediaLoading/browserFixture'
useAssetFixture()
import { cleanup, fireEvent, render, screen, waitFor, within } from '@testing-library/react'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'

const mocks = vi.hoisted(() => ({
  getThumbnailURL: vi.fn(),
  reorder: vi.fn(),
  removeMedia: vi.fn(),
  album: {
    id: 7,
    name: 'Trip',
    description: null,
    coverMediaId: 42,
    createdAt: '2026-01-01',
    media: [
      { id: 42, originalFilename: 'first.jpg' },
      { id: 43, originalFilename: 'second.jpg' },
      { id: 44, originalFilename: 'third.jpg' },
    ],
  },
}))

vi.mock('../../../../src/frontend/api/media', () => ({
  mediaApi: {
    getPreviewURL: (id: number) => `/api/v1/media/${id}/preview`,
    getThumbnailURL: mocks.getThumbnailURL,
  },
}))

vi.mock('../../../../src/frontend/hooks/useAlbums', () => ({
  useAlbum: () => ({
    data: mocks.album,
    isLoading: false,
    error: null,
  }),
  useReorderAlbum: () => ({ mutateAsync: mocks.reorder, isPending: false }),
  useRemoveAlbumMedia: () => ({
    mutate: (
      variables: { albumId: number; mediaIds: number[] },
      callbacks: { onSuccess: () => void }
    ) => {
      mocks.removeMedia(variables)
      callbacks.onSuccess()
    },
    isPending: false,
  }),
}))

import AlbumView from '../../../../src/frontend/components/albums/AlbumView'

describe('AlbumView', () => {
  beforeEach(() => {
    mocks.getThumbnailURL.mockImplementation((mediaId: number) => `thumb-${mediaId}`)
    mocks.reorder.mockResolvedValue(undefined)
    mocks.removeMedia.mockResolvedValue(undefined)
  })

  it('selects multiple media and removes only those items from the album', async () => {
    render(<AlbumView albumId={7} onBack={vi.fn()} onPhotoClick={vi.fn()} />)

    fireEvent.click(screen.getByRole('button', { name: 'Select' }))
    fireEvent.click(await screen.findByRole('button', { name: 'Select first.jpg' }))
    fireEvent.click(screen.getByRole('button', { name: 'Select third.jpg' }))
    fireEvent.click(screen.getByRole('button', { name: 'Remove from album' }))
    fireEvent.click(
      within(screen.getByRole('alertdialog')).getByRole('button', {
        name: 'Remove from album',
      })
    )

    await waitFor(() =>
      expect(mocks.removeMedia).toHaveBeenCalledWith({
        albumId: 7,
        mediaIds: [42, 44],
      })
    )
    expect(screen.queryByRole('img', { name: 'first.jpg' })).toBeNull()
    expect(screen.getByRole('img', { name: 'second.jpg' })).toBeTruthy()
  })

  afterEach(() => {
    cleanup()
    vi.clearAllMocks()
  })

  it('loads album media thumbnails lazily with direct thumbnail URLs', async () => {
    render(<AlbumView albumId={7} onBack={vi.fn()} onPhotoClick={vi.fn()} />)

    expect(mocks.getThumbnailURL).toHaveBeenCalledWith(42, 'normal')
    const image = await screen.findByRole('img', { name: 'first.jpg' })
    expect(image.getAttribute('src')).toMatch(/^blob:/)
    expect(image.getAttribute('loading')).toBe('lazy')
  })

  it('submits the complete latest order after a drag', async () => {
    render(<AlbumView albumId={7} onBack={vi.fn()} onPhotoClick={vi.fn()} />)
    const first = (await screen.findByRole('img', { name: 'first.jpg' })).parentElement
    const third = (await screen.findByRole('img', { name: 'third.jpg' })).parentElement
    if (!first || !third) throw new Error('album media containers are missing')

    fireEvent.dragStart(first, { dataTransfer: { effectAllowed: 'move' } })
    fireEvent.dragOver(third)
    fireEvent.drop(third)

    await waitFor(() =>
      expect(mocks.reorder).toHaveBeenCalledWith({
        albumId: 7,
        mediaIds: [43, 44, 42],
      })
    )
  })

  it('rolls back the local order when persistence fails', async () => {
    mocks.reorder.mockRejectedValue(new Error('failed'))
    render(<AlbumView albumId={7} onBack={vi.fn()} onPhotoClick={vi.fn()} />)
    const first = (await screen.findByRole('img', { name: 'first.jpg' })).parentElement
    const third = (await screen.findByRole('img', { name: 'third.jpg' })).parentElement
    if (!first || !third) throw new Error('album media containers are missing')

    fireEvent.dragStart(first, { dataTransfer: { effectAllowed: 'move' } })
    fireEvent.dragOver(third)
    fireEvent.drop(third)

    expect((await screen.findByRole('alert')).textContent).toBe('Could not save the album order.')
    expect(screen.getAllByRole('img').map((image) => image.getAttribute('alt'))).toEqual([
      'first.jpg',
      'second.jpg',
      'third.jpg',
    ])
  })

  it('restores confirmed order and clears drag state when a drag ends without dropping', async () => {
    render(<AlbumView albumId={7} onBack={vi.fn()} onPhotoClick={vi.fn()} />)
    const first = (await screen.findByRole('img', { name: 'first.jpg' })).parentElement
    const third = (await screen.findByRole('img', { name: 'third.jpg' })).parentElement
    if (!first || !third) throw new Error('album media containers are missing')

    fireEvent.dragStart(first, { dataTransfer: { effectAllowed: 'move' } })
    fireEvent.dragOver(third)
    expect(screen.getAllByRole('img').map((image) => image.getAttribute('alt'))).toEqual([
      'second.jpg',
      'third.jpg',
      'first.jpg',
    ])

    fireEvent.dragEnd(first)

    expect(mocks.reorder).not.toHaveBeenCalled()
    expect(screen.getAllByRole('img').map((image) => image.getAttribute('alt'))).toEqual([
      'first.jpg',
      'second.jpg',
      'third.jpg',
    ])
    expect(first.className).not.toContain('opacity-25')
  })
})
