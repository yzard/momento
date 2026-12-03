import { act, cleanup, fireEvent, render, screen } from '@testing-library/react'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'

const mocks = vi.hoisted(() => ({
  useTimelineMarkers: vi.fn(),
  useTimelineWindow: vi.fn(),
}))

vi.mock('../../../../src/frontend/hooks/useTimeline', () => ({
  useTimelineMarkers: mocks.useTimelineMarkers,
  useTimelineWindow: mocks.useTimelineWindow,
}))

import TimelineView from '../../../../src/frontend/components/timeline/TimelineView'

describe('TimelineView', () => {
  beforeEach(() => {
    vi.stubGlobal('requestAnimationFrame', (callback: FrameRequestCallback) => {
      callback(0)
      return 1
    })
    vi.stubGlobal('cancelAnimationFrame', vi.fn())
    HTMLElement.prototype.scrollTo = vi.fn()
    mocks.useTimelineMarkers.mockReturnValue({
      data: { markers: [] },
      dataUpdatedAt: 1,
      isLoading: false,
      error: null,
    })
    mocks.useTimelineWindow.mockReturnValue({
      groups: [],
      hasNextPage: false,
      hasPreviousPage: false,
      isFetching: false,
      isLoadingOlder: false,
      isLoadingNewer: false,
      isLoading: false,
      error: null,
      loadOlder: vi.fn(),
      loadNewer: vi.fn(),
    })
  })

  afterEach(() => {
    cleanup()
    vi.clearAllMocks()
    vi.unstubAllGlobals()
  })

  it('keeps the date and page title in one scroll area and reserves the resized title height', () => {
    let resize = () => {}
    let header: HTMLElement
    vi.stubGlobal(
      'ResizeObserver',
      class {
        constructor(callback: () => void) {
          resize = callback
        }
        observe(element: HTMLElement) {
          header = element
        }
        disconnect() {}
      }
    )
    mocks.useTimelineMarkers.mockReturnValue({
      data: { markers: [{ label: '2026-11', anchorDate: '2026-11-01' }] },
    })
    mocks.useTimelineWindow.mockReturnValue({
      groups: [{ date: '2026', media: [] }],
      loadOlder: vi.fn(),
      loadNewer: vi.fn(),
    })
    render(
      <TimelineView
        header={<h1>Timeline</h1>}
        message={null}
        onPhotoClick={vi.fn()}
        selection={null}
        groupBy="year"
        search=""
        mediaType={null}
        classification={null}
      />
    )
    const date = screen.getByRole('heading', { name: '2026' }).parentElement!
    const title = screen.getByRole('heading', { name: 'Timeline' })
    expect(date.className).not.toMatch(/glass-header|sticky/)
    expect(date.closest('.overflow-y-auto')).toBe(title.closest('.overflow-y-auto'))
    Object.defineProperty(header!, 'offsetHeight', { value: 128 })
    act(() => resize())
    const viewport = date.closest<HTMLElement>('[style*="--timeline-header-height"]')
    date.parentElement!.getBoundingClientRect = () => ({ bottom: 400 }) as DOMRect
    const capsule = viewport!.querySelector('[data-timeline-date-capsule]')!
    const scroll = date.closest('.overflow-y-auto')!
    date.getBoundingClientRect = () => ({ bottom: 129 }) as DOMRect
    fireEvent.scroll(scroll)
    expect(capsule.classList.contains('invisible')).toBe(true)
    date.getBoundingClientRect = () => ({ bottom: 128 }) as DOMRect
    fireEvent.scroll(scroll)
    expect(capsule.classList.contains('visible')).toBe(true)
    expect(capsule.textContent).toBe('2026')
    expect(capsule.getAttribute('aria-hidden')).toBe('true')
    expect(viewport?.style.getPropertyValue('--timeline-header-height')).toBe('128px')
  })

  it('shows screenshot-specific empty copy and propagates classification', () => {
    render(
      <TimelineView
        header={<h1>Timeline</h1>}
        message={null}
        onPhotoClick={vi.fn()}
        selection={null}
        groupBy="day"
        search=""
        mediaType="image"
        classification="screenshot"
      />
    )

    expect(screen.getByText('No screenshots yet')).toBeTruthy()
    expect(
      screen.getByText('Screenshots identified by Screenshot Detection will appear here.')
    ).toBeTruthy()
    expect(mocks.useTimelineMarkers).toHaveBeenCalledWith('image', 'screenshot', '')
    expect(mocks.useTimelineWindow).toHaveBeenCalledWith(
      expect.objectContaining({ classification: 'screenshot' })
    )
  })

  it('shows document-specific search empty copy', () => {
    render(
      <TimelineView
        header={<h1>Timeline</h1>}
        message={null}
        onPhotoClick={vi.fn()}
        selection={null}
        groupBy="day"
        search="invoice"
        mediaType="image"
        classification="document"
      />
    )

    expect(screen.getByText('No matching documents')).toBeTruthy()
    expect(screen.getByText('No documents matched "invoice".')).toBeTruthy()
  })
})
