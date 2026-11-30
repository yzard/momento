import { act, render, waitFor, cleanup } from '@testing-library/react'
import { afterEach, it, expect, vi } from 'vitest'
import { useProgressiveImage } from '../../../src/frontend/hooks/useProgressiveImage'
afterEach(() => {
  cleanup()
  vi.unstubAllGlobals()
})
it('waits for visibility and aborts the request when the tile disappears', async () => {
  let visible: () => void = () => {}
  vi.stubGlobal(
    'IntersectionObserver',
    class {
      constructor(cb: (v: unknown[]) => void) {
        visible = () => cb([{ isIntersecting: true }])
      }
      observe() {}
      disconnect() {}
    }
  )
  const request = vi.fn().mockImplementation(() => new Promise(() => {}))
  vi.stubGlobal('fetch', request)
  function Tile() {
    const { targetRef } = useProgressiveImage<HTMLDivElement>({
      mediaId: 1,
      variants: { thumbnail: '/thumb', preview: null },
      priority: 2,
      rootMargin: '0px',
    })
    return <div ref={targetRef} />
  }
  const view = render(<Tile />)
  expect(request).not.toHaveBeenCalled()
  act(visible)
  await waitFor(() => expect(request).toHaveBeenCalledTimes(1))
  view.unmount()
  await waitFor(() => expect(request.mock.calls[0][1].signal.aborted).toBe(true))
})

it.each([true, false])(
  'keeps the thumbnail visible during preview decode or failure (%s)',
  async (success) => {
    const id = success ? 71 : 72
    vi.stubGlobal(
      'IntersectionObserver',
      class {
        constructor(private cb: (e: unknown[]) => void) {}
        observe() {
          this.cb([{ isIntersecting: true }])
        }
        disconnect() {}
      }
    )
    const width = vi.spyOn(HTMLElement.prototype, 'clientWidth', 'get').mockReturnValue(600)
    const request = vi.fn(async (path: string) =>
      path.endsWith('preview') && !success
        ? new Response('', { status: 500 })
        : new Response('image', { status: 200, headers: { 'Content-Length': '5' } })
    )
    vi.stubGlobal('fetch', request)
    URL.createObjectURL = vi.fn().mockReturnValueOnce('blob:thumb').mockReturnValue('blob:large')
    URL.revokeObjectURL = vi.fn()
    let decode: () => void = () => {}
    HTMLImageElement.prototype.decode = vi.fn(
      () =>
        new Promise<void>((r) => {
          decode = r
        })
    )
    function Tile() {
      const { targetRef, thumbnailUrl, previewUrl } = useProgressiveImage<HTMLDivElement>({
        mediaId: id,
        variants: { thumbnail: '/' + id + '/thumb', preview: '/' + id + '/preview' },
        priority: 2,
        rootMargin: '0px',
      })
      return <div ref={targetRef}>{previewUrl ?? thumbnailUrl}</div>
    }
    try {
      const { container } = render(<Tile />)
      await waitFor(() => expect(container.textContent).toBe('blob:thumb'))
      await waitFor(() => expect(request).toHaveBeenCalledTimes(2))
      expect(container.textContent).toBe('blob:thumb')
      if (success) {
        await waitFor(() => expect(HTMLImageElement.prototype.decode).toHaveBeenCalled())
        await act(async () => decode())
        expect(container.textContent).toBe('blob:large')
      }
    } finally {
      width.mockRestore()
    }
  }
)
