import { useAssetFixture } from '../../lib/mediaLoading/browserFixture'
useAssetFixture()
import { act, fireEvent, render } from '@testing-library/react'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'

import type { Media } from '../../../../src/frontend/api/types'

const mocks = vi.hoisted(() => ({
  getFileStreamURL: vi.fn(),
  getThumbnailURL: vi.fn(),
}))

vi.mock('../../../../src/frontend/api/media', () => ({
  mediaApi: {
    getFileStreamURL: mocks.getFileStreamURL,
    getPreviewURL: (id: number) => `/api/v1/media/${id}/preview`,
    getThumbnailURL: mocks.getThumbnailURL,
  },
}))

import PhotoGrid from '../../../../src/frontend/components/timeline/PhotoGrid'

const video = {
  id: 5,
  mediaType: 'video',
  mimeType: 'video/mp4',
  originalFilename: 'preview.mp4',
  durationSeconds: 60,
} as Media

describe('PhotoGrid', () => {
  beforeEach(() => {
    vi.useFakeTimers()
    mocks.getFileStreamURL.mockReset()
    mocks.getThumbnailURL.mockReset().mockReturnValue('/api/v1/media/5/thumbnail')
    mocks.getFileStreamURL.mockResolvedValue('/stream/5?ticket=signed')
  })

  afterEach(() => {
    vi.useRealTimers()
  })

  it('requests a stream ticket only after the hover preview delay', async () => {
    const view = render(<PhotoGrid media={[video]} onPhotoClick={vi.fn()} selection={null} />)
    const tile = view.getByRole('button')

    fireEvent.mouseEnter(tile)
    expect(mocks.getFileStreamURL).not.toHaveBeenCalled()
    await act(async () => {
      vi.advanceTimersByTime(500)
      await Promise.resolve()
      await Promise.resolve()
    })

    expect(mocks.getFileStreamURL).toHaveBeenCalledWith(5, 'preview')
    expect(view.container.querySelector('video')?.getAttribute('src')).toBe(
      '/stream/5?ticket=signed'
    )
  })

  it('toggles media instead of opening it while selection is active', () => {
    const openMedia = vi.fn()
    const toggleSelection = vi.fn()
    const view = render(
      <PhotoGrid
        media={[video]}
        onPhotoClick={openMedia}
        selection={{ selectedMediaIds: new Set([5]), toggleSelection }}
      />
    )

    fireEvent.click(view.getByRole('button', { name: 'Deselect preview.mp4' }))

    expect(toggleSelection).toHaveBeenCalledWith(5)
    expect(openMedia).not.toHaveBeenCalled()
  })
})
