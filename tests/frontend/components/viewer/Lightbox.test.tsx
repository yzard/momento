import 'fake-indexeddb/auto'
import { Blob as NodeBlob } from 'node:buffer'
import { activateNamespace } from '../../../../src/frontend/lib/mediaLoading/cache/namespace'
import { scheduler } from '../../../../src/frontend/lib/mediaLoading/loadScheduler'
import { useAssetFixture } from '../../lib/mediaLoading/browserFixture'
useAssetFixture()
import { cleanup, fireEvent, render, screen, waitFor } from '@testing-library/react'
import { BrowserRouter, MemoryRouter, useLocation } from 'react-router-dom'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'

const mocks = vi.hoisted(() => ({
  getBatch: vi.fn(),
  getPreviewURL: vi.fn(),
  getFileStreamURL: vi.fn(),
}))

vi.mock('../../../../src/frontend/api/media', () => ({
  mediaApi: {
    getBatch: mocks.getBatch,
    getPreviewURL: mocks.getPreviewURL,
    getFileStreamURL: mocks.getFileStreamURL,
    getThumbnailURL: (id: number, size: string) => `/thumbnail/${id}/${size}`,
  },
}))

vi.mock('../../../../src/frontend/components/viewer/MediaDetails', () => ({
  MediaDetails: () => null,
}))

import Lightbox from '../../../../src/frontend/components/viewer/Lightbox'
import ManagedLightbox from '../../../../src/frontend/components/viewer/ManagedLightbox'
import { useCollectionLightbox } from '../../../../src/frontend/hooks/useCollectionLightbox'

function CollectionViewerHarness() {
  const controller = useCollectionLightbox()
  const location = useLocation()
  return (
    <>
      <div data-testid="route">{location.pathname}</div>
      <button onClick={() => controller.open(1, [1, 2])}>Open viewer</button>
      <ManagedLightbox controller={controller} />
    </>
  )
}

describe('Lightbox', () => {
  const photo = (id: number) => ({
    id,
    mediaType: 'image',
    originalFilename: `${id}.jpg`,
  })
  function viewer(ids: number[], index: number, onIndexChange = vi.fn()) {
    return (
      <MemoryRouter>
        <Lightbox
          manageHistory={false}
          mediaIds={ids}
          currentIndex={index}
          onClose={vi.fn()}
          onIndexChange={onIndexChange}
        />
      </MemoryRouter>
    )
  }

  it('shows place and capture time in the dark viewer with Close first', async () => {
    mocks.getBatch.mockResolvedValue([
      { ...photo(71), locationCity: 'Boston', createdAt: '2026-01-10T12:00:00Z' },
    ])
    render(viewer([71], 0))
    const title = await screen.findByText('Boston')
    expect(title.closest('.dark')).toBeTruthy()
    expect(title.parentElement?.textContent).toContain('Jan 10, 2026')
    expect(title.parentElement?.textContent).not.toContain('71.jpg')
    const close = screen.getByRole('button', { name: 'Close viewer' })
    expect(
      close.compareDocumentPosition(screen.getByRole('button', { name: 'Toggle details' })) &
        Node.DOCUMENT_POSITION_FOLLOWING
    ).toBeTruthy()
  })

  it('shows the loader on a preview miss, then the contained preview, without requesting the thumbnail', async () => {
    mocks.getBatch.mockResolvedValue([{ ...photo(6701), width: 800, height: 200 }])
    vi.mocked(fetch).mockResolvedValueOnce(
      new Response(JSON.stringify({ code: 'preview_not_ready' }), {
        status: 409,
        headers: { 'Retry-After': '1' },
      })
    )
    let finish!: () => void
    HTMLImageElement.prototype.decode = vi.fn(
      () =>
        new Promise<void>((resolve) => {
          finish = resolve
        })
    )
    render(viewer([6701], 0))
    await waitFor(() => expect(fetch).toHaveBeenCalled())
    expect(screen.getByLabelText('Loading media')).toBeTruthy()
    expect(screen.queryByText('Photo unavailable')).toBeNull()
    await waitFor(() => expect(finish).toBeTypeOf('function'), { timeout: 4000 })
    expect(screen.getByLabelText('Loading media')).toBeTruthy()
    expect(screen.queryByRole('img', { name: '6701.jpg' })).toBeNull()
    expect(vi.mocked(fetch).mock.calls.map(([url]) => String(url))).not.toContain(
      '/thumbnail/6701/normal'
    )
    finish()
    const image = await screen.findByRole<HTMLImageElement>('img', { name: '6701.jpg' })
    expect(image.style.objectFit).toBe('contain')
    Object.defineProperties(image, {
      naturalWidth: { value: 30 },
      naturalHeight: { value: 40 },
    })
    fireEvent.load(image)
    expect(image.style.aspectRatio).toBe('0.75')
    expect(image.style.width).toBe('min(100cqw, 75cqh)')
  })

  it('shows the failure text when the preview fails without requesting a thumbnail', async () => {
    mocks.getBatch.mockResolvedValue([{ ...photo(6703), width: 800, height: 200 }])
    vi.mocked(HTMLImageElement.prototype.decode).mockRejectedValue(new Error('Invalid preview'))
    render(viewer([6703], 0))
    expect(await screen.findByText('Failed to load media')).toBeTruthy()
    expect(screen.queryByRole('img', { name: '6703.jpg' })).toBeNull()
    expect(vi.mocked(fetch).mock.calls.map(([url]) => String(url))).not.toContain(
      '/thumbnail/6703/normal'
    )
  })

  it('enlarges a small landscape preview to fit the stage when dimensions are missing', async () => {
    mocks.getBatch.mockResolvedValue([photo(6702)])
    render(viewer([6702], 0))
    const image = await screen.findByRole<HTMLImageElement>('img', { name: '6702.jpg' })
    expect(image.style.objectFit).toBe('contain')
    expect(image.style.width).toBe('100%')
    expect(image.style.height).toBe('100%')
    Object.defineProperties(image, {
      naturalWidth: { value: 40 },
      naturalHeight: { value: 25 },
    })
    fireEvent.load(image)
    expect(image.style.aspectRatio).toBe('1.6')
    expect(image.style.width).toBe('min(100cqw, 160cqh)')
  })

  it('reopens a versioned photo directly from memory and IndexedDB without asset requests', async () => {
    const id = 8101
    activateNamespace(1, true)
    vi.stubGlobal('Blob', NodeBlob)
    const serveAsset = fetch
    const lookup = vi.fn((url: RequestInfo | URL, init?: RequestInit) =>
      String(url).endsWith('/normal')
        ? Promise.reject(new Error('Normal thumbnail unavailable'))
        : serveAsset(url, init)
    )
    vi.stubGlobal('fetch', lookup)
    mocks.getBatch.mockResolvedValue([{ ...photo(id), assetVersion: 'A', width: 80, height: 40 }])
    const open = () => render(viewer([id], 0))
    const first = open()
    const image = () => screen.getByRole('img', { name: `${id}.jpg` })
    await waitFor(() => expect(image().style.objectFit).toBe('contain'))
    await waitFor(() =>
      expect(
        first.container.querySelector('[aria-current="true"] img')?.getAttribute('src')
      ).toBeTruthy()
    )
    first.unmount()

    const decode = vi
      .spyOn(HTMLImageElement.prototype, 'decode')
      .mockImplementation(() => new Promise(() => {}))
    try {
      for (const disk of [false, true]) {
        if (disk) scheduler.clearMemory()
        lookup.mockClear()
        const frames: string[] = []
        const observer = new MutationObserver(() => {
          const photo = screen.queryByRole('img', { name: `${id}.jpg` })
          if (photo) frames.push(photo.style.objectFit)
        })
        observer.observe(document.body, { subtree: true, childList: true, attributes: true })
        try {
          const reopened = open()
          await waitFor(() => expect(image().style.objectFit).toBe('contain'))
          expect(frames.length).toBeGreaterThan(0)
          expect(new Set(frames)).toEqual(new Set(['contain']))
          expect(lookup).not.toHaveBeenCalled()
          expect(decode).not.toHaveBeenCalled()
          reopened.unmount()
        } finally {
          observer.disconnect()
        }
      }
    } finally {
      scheduler.reset()
    }
  })

  it('keeps strip nodes and their pinned URLs through three forward pages and a return', async () => {
    const ids = Array.from({ length: 9 }, (_, i) => i + 9400)
    const versions = ids.map(() => 'warm')
    const { loadMediaAsset } =
      await import('../../../../src/frontend/lib/mediaLoading/cache/loadMediaAsset')
    activateNamespace(1, true)
    vi.stubGlobal('Blob', NodeBlob)
    for (const mediaId of ids) {
      const hit = await loadMediaAsset({
        ref: { mediaId, assetVersion: 'warm' },
        rep: 'tiny',
        url: '/thumbnail/' + mediaId + '/tiny',
        priority: 3,
        signal: new AbortController().signal,
      })
      hit.release()
    }
    vi.mocked(fetch).mockClear()
    vi.spyOn(HTMLElement.prototype, 'clientWidth', 'get').mockReturnValue(600)
    mocks.getBatch.mockImplementation(async (batch: number[]) =>
      batch.map((id) => ({ ...photo(id), assetVersion: 'warm' }))
    )
    const page = (index: number) => (
      <MemoryRouter>
        <Lightbox
          currentIndex={index}
          mediaIds={ids}
          versions={versions}
          manageHistory={false}
          onClose={vi.fn()}
          onIndexChange={vi.fn()}
        />
      </MemoryRouter>
    )
    const view = render(page(2))
    const region = screen.getByRole('region', { name: 'Media thumbnails' })
    const images = [...region.querySelectorAll('img')]
    expect(images).toHaveLength(ids.length)
    const urls = images.map((image) => image.getAttribute('src'))
    expect(urls.every((url) => url?.startsWith('blob:'))).toBe(true)
    const changes: MutationRecord[] = []
    const observer = new MutationObserver((records) => changes.push(...records))
    observer.observe(region, {
      subtree: true,
      childList: true,
      attributes: true,
      attributeFilter: ['src'],
    })
    try {
      for (const index of [3, 4, 5, 4]) {
        view.rerender(page(index))
        await screen.findByRole('img', { name: ids[index] + '.jpg' })
        expect([...region.querySelectorAll('img')]).toEqual(images)
        expect(images.map((image) => image.getAttribute('src'))).toEqual(urls)
      }
      expect(changes).toHaveLength(0)
      expect(
        vi.mocked(fetch).mock.calls.filter(([url]) => String(url).endsWith('/tiny'))
      ).toHaveLength(0)
    } finally {
      observer.disconnect()
      view.unmount()
      scheduler.reset()
      vi.restoreAllMocks()
    }
  })

  it('loads only the visible item in a large group and preserves the global position', async () => {
    mocks.getBatch.mockImplementation(async (ids: number[]) => ids.map(photo))
    const ids = Array.from({ length: 1500 }, (_, i) => i + 1)
    const change = vi.fn()
    const view = render(viewer(ids, 900, change))
    await screen.findByRole('img', { name: '901.jpg' })
    expect(mocks.getBatch).toHaveBeenCalledWith([899, 900, 901, 902, 903], expect.any(AbortSignal))
    expect(screen.getByText('901 / 1500')).toBeTruthy()
    fireEvent.click(screen.getByRole('button', { name: 'Next media' }))
    expect(change).toHaveBeenCalledWith(901)
    view.rerender(viewer(ids, 901, change))
    await screen.findByRole('img', { name: '902.jpg' })
    view.rerender(viewer([...ids], 1499, change))
    await screen.findByRole('img', { name: '1500.jpg' })
    expect(screen.queryByRole('button', { name: 'Next media' })).toBeNull()
    expect(mocks.getBatch.mock.calls.map(([batch]) => batch)).toEqual([
      [899, 900, 901, 902, 903],
      [900, 901, 902, 903, 904],
      [1498, 1499, 1500],
    ])
    view.rerender(viewer([...ids], 1499, change))
    expect(mocks.getBatch).toHaveBeenCalledTimes(3)
  })

  it('cancels obsolete loads and ignores late responses after navigation and close', async () => {
    let finish!: (items: ReturnType<typeof photo>[]) => void
    mocks.getBatch
      .mockImplementationOnce(
        () =>
          new Promise((resolve) => {
            finish = resolve
          })
      )
      .mockImplementation(async (ids: number[]) => ids.map(photo))
    const view = render(viewer([1, 2], 0))
    const signal = mocks.getBatch.mock.calls[0][1] as AbortSignal
    view.rerender(viewer([1, 2], 1))
    await screen.findByRole('img', { name: '2.jpg' })
    expect(signal.aborted).toBe(true)
    finish([photo(1)])
    await waitFor(() => expect(screen.queryByRole('img', { name: '1.jpg' })).toBeNull())
    view.unmount()
    expect((mocks.getBatch.mock.calls[1][1] as AbortSignal).aborted).toBe(true)
  })

  it('keeps navigation and retry available for missing or failed media', async () => {
    mocks.getBatch
      .mockResolvedValueOnce([])
      .mockRejectedValueOnce(new Error('offline'))
      .mockResolvedValueOnce([photo(2)])
    const view = render(viewer([1, 2], 0))
    await screen.findByRole('alert')
    expect(screen.getByRole('button', { name: 'Close viewer' })).toBeTruthy()
    expect(screen.getByRole('button', { name: 'Next media' })).toBeTruthy()
    view.rerender(viewer([1, 2], 1))
    await screen.findByRole('alert')
    fireEvent.click(screen.getByRole('button', { name: 'Retry' }))
    await screen.findByRole('img', { name: '2.jpg' })
    expect(screen.getByText('2 / 2')).toBeTruthy()
  })

  beforeEach(() => {
    vi.stubGlobal(
      'ResizeObserver',
      class {
        observe() {}
        disconnect() {}
      }
    )
    mocks.getBatch.mockReset()
    mocks.getPreviewURL.mockReset()
    mocks.getPreviewURL.mockImplementation((id: number) => `/api/v1/media/${id}/preview`)
    mocks.getFileStreamURL.mockReset()
    mocks.getFileStreamURL.mockImplementation(async (id: number) => `/stream/${id}`)
    mocks.getBatch.mockResolvedValue([
      { id: 1, mediaType: 'image', originalFilename: 'first.jpg' },
      { id: 2, mediaType: 'image', originalFilename: 'second.jpg' },
    ])
  })

  afterEach(() => {
    cleanup()
    vi.restoreAllMocks()
    vi.unstubAllGlobals()
  })

  it('keeps native video controls without advertising a caption track', async () => {
    mocks.getBatch.mockResolvedValue([{ id: 1, mediaType: 'video', originalFilename: 'video.mp4' }])
    const { container } = render(viewer([1], 0))
    await waitFor(() => {
      const video = container.querySelector('video')
      expect(video?.controls).toBe(true)
      expect(video?.querySelector('track')).toBeNull()
    })
  })

  it('seeks videos with arrow keys without navigating media or changing volume', async () => {
    mocks.getBatch.mockResolvedValue([{ id: 1, mediaType: 'video', originalFilename: 'video.mp4' }])
    const change = vi.fn()
    const { container } = render(viewer([1, 2], 0, change))
    await waitFor(() => expect(container.querySelector('video')).toBeTruthy())
    const video = container.querySelector('video')!
    Object.defineProperty(video, 'duration', {
      configurable: true,
      value: 120,
    })
    video.currentTime = 70
    video.volume = 0.5
    for (const [key, position] of [
      ['ArrowLeft', 65],
      ['ArrowRight', 70],
      ['ArrowDown', 10],
      ['ArrowUp', 70],
      ['ArrowUp', 120],
      ['ArrowDown', 60],
      ['ArrowDown', 0],
      ['ArrowLeft', 0],
    ] as const) {
      expect(fireEvent.keyDown(video, { key })).toBe(false)
      expect(video.currentTime).toBe(position)
    }
    expect(change).not.toHaveBeenCalled()
    expect(video.volume).toBe(0.5)
    expect(fireEvent.keyDown(video, { key: 'ArrowRight', ctrlKey: true })).toBe(true)
    expect(video.currentTime).toBe(0)
    const input = document.createElement('input')
    container.appendChild(input)
    expect(fireEvent.keyDown(input, { key: 'ArrowRight' })).toBe(true)
    expect(video.currentTime).toBe(0)
  })

  it('ignores seeks before video metadata loads and keeps photo arrow navigation', async () => {
    mocks.getBatch.mockResolvedValueOnce([
      { id: 1, mediaType: 'video', originalFilename: 'video.mp4' },
    ])
    const change = vi.fn()
    const view = render(viewer([1, 2], 0, change))
    await waitFor(() => expect(view.container.querySelector('video')).toBeTruthy())
    const video = view.container.querySelector('video')!
    fireEvent.keyDown(video, { key: 'ArrowRight' })
    expect(video.currentTime).toBe(0)
    expect(change).not.toHaveBeenCalled()
    mocks.getBatch.mockResolvedValueOnce([photo(2)])
    view.rerender(viewer([1, 2], 1, change))
    await screen.findByRole('img', { name: '2.jpg' })
    fireEvent.keyDown(window, { key: 'ArrowLeft' })
    expect(change).toHaveBeenCalledWith(0)
  })

  it.each(['/faces/5', '/places/7'])(
    'closes %s viewer with X and browser back one layer at a time',
    async (path) => {
      window.history.replaceState({}, '', path)
      render(
        <BrowserRouter>
          <CollectionViewerHarness />
        </BrowserRouter>
      )
      const pushState = vi.spyOn(window.history, 'pushState')
      fireEvent.click(screen.getByRole('button', { name: 'Open viewer' }))
      const close = await screen.findByRole('button', { name: 'Close viewer' })
      expect(pushState).toHaveBeenCalledTimes(1)
      fireEvent.click(close)
      await waitFor(() => expect(screen.queryByRole('button', { name: 'Close viewer' })).toBeNull())
      expect(screen.getByTestId('route').textContent).toBe(path)
      fireEvent.click(screen.getByRole('button', { name: 'Open viewer' }))
      await screen.findByRole('button', { name: 'Close viewer' })
      window.history.back()
      await waitFor(() => expect(screen.queryByRole('button', { name: 'Close viewer' })).toBeNull())
      expect(screen.getByTestId('route').textContent).toBe(path)
      window.history.forward()
      fireEvent.click(await screen.findByRole('button', { name: 'Close viewer' }))
      await waitFor(() => expect(screen.queryByRole('button', { name: 'Close viewer' })).toBeNull())
    }
  )

  it.each(['photo.nef', 'photo.heic', 'video.mp4'])(
    'downloads original bytes for %s',
    async (filename) => {
      mocks.getBatch.mockResolvedValueOnce([
        {
          id: 1,
          mediaType: filename.endsWith('mp4') ? 'video' : 'image',
          originalFilename: filename,
        },
      ])
      const clicked: HTMLAnchorElement[] = []
      vi.spyOn(HTMLAnchorElement.prototype, 'click').mockImplementation(function (
        this: HTMLAnchorElement
      ) {
        clicked.push(this)
      })
      render(
        <MemoryRouter>
          <Lightbox
            manageHistory={true}
            mediaIds={[1]}
            currentIndex={0}
            onClose={vi.fn()}
            onIndexChange={vi.fn()}
          />
        </MemoryRouter>
      )
      fireEvent.click(await screen.findByRole('button', { name: 'Download original' }))
      await waitFor(() => expect(clicked).toHaveLength(1))
      expect(clicked[0].getAttribute('href')).toBe('/stream/1')
      expect(clicked[0].download).toBe(filename)
      expect(mocks.getFileStreamURL).toHaveBeenCalledWith(1, 'original')
      expect(document.body.contains(clicked[0])).toBe(false)
    }
  )

  it('shows download errors and permits retry', async () => {
    mocks.getFileStreamURL.mockRejectedValueOnce(new Error('unavailable'))
    render(
      <MemoryRouter>
        <Lightbox
          manageHistory={true}
          mediaIds={[1]}
          currentIndex={0}
          onClose={vi.fn()}
          onIndexChange={vi.fn()}
        />
      </MemoryRouter>
    )
    fireEvent.click(await screen.findByRole('button', { name: 'Download original' }))
    expect((await screen.findByRole('alert')).textContent).toContain('Unable to download original')
    expect(screen.getByRole('button', { name: 'Download original' }).hasAttribute('disabled')).toBe(
      false
    )
  })

  it('updates the binary preview URL when the selected media changes', async () => {
    const view = render(
      <MemoryRouter>
        <Lightbox
          manageHistory={true}
          mediaIds={[1, 2]}
          currentIndex={0}
          onClose={vi.fn()}
          onIndexChange={vi.fn()}
        />
      </MemoryRouter>
    )
    expect((await screen.findByRole('img', { name: 'first.jpg' })).getAttribute('src')).toMatch(
      /^blob:/
    )

    view.rerender(
      <MemoryRouter>
        <Lightbox
          manageHistory={true}
          mediaIds={[1, 2]}
          currentIndex={1}
          onClose={vi.fn()}
          onIndexChange={vi.fn()}
        />
      </MemoryRouter>
    )
    expect((await screen.findByRole('img', { name: 'second.jpg' })).getAttribute('src')).toMatch(
      /^blob:/
    )
  })

  it('loads video through an asynchronous media access ticket', async () => {
    mocks.getBatch.mockResolvedValueOnce([
      { id: 7, mediaType: 'video', originalFilename: 'video.mp4' },
    ])

    const view = render(
      <MemoryRouter>
        <Lightbox
          manageHistory={true}
          mediaIds={[7]}
          currentIndex={0}
          onClose={vi.fn()}
          onIndexChange={vi.fn()}
        />
      </MemoryRouter>
    )

    await waitFor(() => expect(mocks.getFileStreamURL).toHaveBeenCalledWith(7, 'preview'))
    await waitFor(() =>
      expect(view.container.querySelector('video')?.getAttribute('src')).toBe('/stream/7')
    )
  })

  it('restores video position after refreshing a failed stream ticket', async () => {
    mocks.getBatch.mockResolvedValueOnce([
      { id: 8, mediaType: 'video', originalFilename: 'long-video.mp4' },
    ])
    mocks.getFileStreamURL
      .mockResolvedValueOnce('/stream/8/first')
      .mockResolvedValueOnce('/stream/8/refreshed')
    const view = render(
      <MemoryRouter>
        <Lightbox
          manageHistory={true}
          mediaIds={[8]}
          currentIndex={0}
          onClose={vi.fn()}
          onIndexChange={vi.fn()}
        />
      </MemoryRouter>
    )
    await waitFor(() =>
      expect(view.container.querySelector('video')?.getAttribute('src')).toBe('/stream/8/first')
    )
    const firstVideo = view.container.querySelector('video') as HTMLVideoElement
    firstVideo.currentTime = 321
    fireEvent.error(firstVideo)
    await waitFor(() =>
      expect(view.container.querySelector('video')?.getAttribute('src')).toBe('/stream/8/refreshed')
    )
    const refreshedVideo = view.container.querySelector('video') as HTMLVideoElement
    fireEvent.loadedMetadata(refreshedVideo)

    expect(refreshedVideo.currentTime).toBe(321)
    expect(mocks.getFileStreamURL).toHaveBeenCalledTimes(2)
  })
})
