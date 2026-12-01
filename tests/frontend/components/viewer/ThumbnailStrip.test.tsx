import { useAssetFixture } from '../../lib/mediaLoading/browserFixture'
import { waitFor, cleanup, fireEvent, render, screen, within } from '@testing-library/react'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { ThumbnailStrip } from '../../../../src/frontend/components/viewer/ThumbnailStrip'

useAssetFixture()
describe('ThumbnailStrip', () => {
  let resize: () => void
  let width: number
  const disconnect = vi.fn()
  beforeEach(() => {
    width = 600
    vi.spyOn(HTMLElement.prototype, 'clientWidth', 'get').mockImplementation(() => width)
    vi.stubGlobal(
      'ResizeObserver',
      class {
        constructor(callback: () => void) {
          resize = callback
        }
        observe() {}
        disconnect = disconnect
      }
    )
  })
  afterEach(() => {
    cleanup()
    vi.restoreAllMocks()
    vi.unstubAllGlobals()
  })

  it('virtualizes a large group, loads tiny thumbnails and selects by global index', async () => {
    const ids = Array.from({ length: 1500 }, (_, i) => i + 100)
    const select = vi.fn()
    const view = render(
      <ThumbnailStrip
        currentVersion={null}
        mediaIds={ids}
        currentIndex={0}
        onIndexChange={select}
      />
    )
    const strip = screen.getByRole('region', { name: 'Media thumbnails' })
    expect(within(strip).getAllByRole('button').length).toBeLessThanOrEqual(33)
    await waitFor(() => expect(strip.querySelector('img')?.src).toMatch(/^blob:/))
    expect(fetch).toHaveBeenCalledWith('/api/v1/media/100/thumbnail/tiny', expect.anything())
    expect(screen.getByRole('button', { name: 'View media 1' }).getAttribute('aria-current')).toBe(
      'true'
    )
    fireEvent.scroll(strip, { target: { scrollLeft: 32410 } })
    expect(screen.queryByRole('button', { name: 'View media 1' })).toBeNull()
    fireEvent.click(screen.getByRole('button', { name: 'View media 1500' }))
    expect(select).toHaveBeenCalledWith(1499)
    expect(within(strip).getAllByRole('button').length).toBeLessThanOrEqual(33)
    view.rerender(
      <ThumbnailStrip
        currentVersion={null}
        mediaIds={ids}
        currentIndex={800}
        onIndexChange={select}
      />
    )
    expect(
      screen.getByRole('button', { name: 'View media 801' }).getAttribute('aria-current')
    ).toBe('true')
    const current = screen.getByRole('button', { name: 'View media 801' })
    const next = screen.getByRole('button', { name: 'View media 802' })
    expect(current.style.width).toBe('30px')
    expect(next.style.width).toBe('20px')
    expect(parseInt(next.style.left) - parseInt(current.style.left) - 30).toBe(2)
    expect(parseInt(current.style.left) + 15 - strip.scrollLeft).toBe(width / 2)
    view.unmount()
    expect(disconnect).toHaveBeenCalled()
  })

  it('changes thumbnail geometry at the desktop breakpoint', () => {
    vi.stubGlobal('matchMedia', () => ({
      matches: true,
      addEventListener: vi.fn(),
      removeEventListener: vi.fn(),
    }))
    render(
      <ThumbnailStrip
        currentVersion={null}
        mediaIds={[1, 2]}
        currentIndex={1}
        onIndexChange={vi.fn()}
      />
    )
    expect(screen.getByRole('button', { name: 'View media 1' }).style.width).toBe('30px')
    expect(screen.getByRole('button', { name: 'View media 2' }).style.width).toBe('44px')
    expect(screen.getByRole('button', { name: 'View media 2' }).style.left).toBe('32px')
  })

  it('recalculates the visible range for viewport resizing and handles an empty group', async () => {
    const { act } = await import('@testing-library/react')
    const ids = Array.from({ length: 2000 }, (_, i) => i + 1)
    const view = render(
      <ThumbnailStrip
        currentVersion={null}
        mediaIds={ids}
        currentIndex={1000}
        onIndexChange={vi.fn()}
      />
    )
    width = 240
    act(() => resize())
    expect(screen.getAllByRole('button').length).toBeLessThanOrEqual(17)
    expect(screen.getByRole('button', { name: 'View media 1001' })).toBeTruthy()
    view.rerender(
      <ThumbnailStrip
        currentVersion={null}
        mediaIds={[]}
        currentIndex={0}
        onIndexChange={vi.fn()}
      />
    )
    expect(screen.queryAllByRole('button')).toHaveLength(0)
  })
})
