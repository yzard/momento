import { cleanup, fireEvent, render, screen, waitFor } from '@testing-library/react'
import { afterEach, describe, expect, it, vi } from 'vitest'

vi.hoisted(() => {
  Object.defineProperty(globalThis.SVGSVGElement.prototype, 'createSVGRect', {
    configurable: true,
    value: () => ({}),
  })
})

vi.mock('../../../../src/frontend/hooks/useMapClusters', () => ({
  useMapClusters: () => ({
    clusters: [],
    isLoading: false,
    error: null,
  }),
}))

vi.mock('../../../../src/frontend/components/map/ClusterMarker', () => ({
  default: () => null,
}))

import MapView from '../../../../src/frontend/components/map/MapView'

describe('MapView', () => {
  afterEach(() => {
    cleanup()
    sessionStorage.clear()
  })

  it('renders detailed OpenStreetMap tiles with visible attribution', async () => {
    const { container } = render(<MapView />)

    await waitFor(() => {
      expect(container.querySelector('img.leaflet-tile')).not.toBeNull()
    })
    expect(container.querySelector('img.leaflet-tile')?.getAttribute('src')).toContain(
      'tile.openstreetmap.org'
    )
    expect(container.textContent).toContain('OpenStreetMap')
  })

  it('sets an origin-only referrer policy on every OSM tile', async () => {
    const { container } = render(<MapView />)

    await waitFor(() => {
      const tiles = container.querySelectorAll<HTMLImageElement>('img.leaflet-tile')
      expect(tiles.length).toBeGreaterThan(0)
      for (const tile of tiles) {
        expect(tile.referrerPolicy).toBe('origin')
      }
    })
  })
})

it.each([false, true])('draws a location fix and respects a prior pan (%s)', async (panned) => {
  sessionStorage.clear()
  const { Map: LeafletMap } =
    await import('../../../../src/frontend/node_modules/leaflet/dist/leaflet-src.js')
  const view = vi.spyOn(LeafletMap.prototype, 'setView')
  const get = vi.fn()
  const secure = Object.getOwnPropertyDescriptor(window, 'isSecureContext')
  const geo = Object.getOwnPropertyDescriptor(navigator, 'geolocation')
  Object.defineProperty(window, 'isSecureContext', { value: true, configurable: true })
  Object.defineProperty(navigator, 'geolocation', {
    value: { getCurrentPosition: get },
    configurable: true,
  })
  try {
    const { container } = render(<MapView />)
    await waitFor(() => expect(container.querySelector('img.leaflet-tile')).not.toBeNull())
    const map = view.mock.contexts.find(
      (instance) => instance.getContainer() === container.querySelector('.leaflet-container')
    )!
    await waitFor(() => expect(map.listens('dragstart')).toBe(true))
    view.mockClear()
    if (panned) map.fire('dragstart')
    const { act } = await import('@testing-library/react')
    act(() => get.mock.calls[0]![0]({ coords: { latitude: 37, longitude: -122, accuracy: 16 } }))
    await waitFor(() =>
      expect(container.querySelector('.leaflet-device-location-pane')).not.toBeNull()
    )
    const centered = view.mock.calls.filter(
      ([point]) => Array.isArray(point) && point[0] === 37 && point[1] === -122
    )
    expect(centered).toHaveLength(panned ? 0 : 1)
    if (!panned) expect(centered[0]?.[1]).toBeGreaterThanOrEqual(12)
    fireEvent.click(screen.getByRole('button', { name: 'Locate me' }))
    expect(get).toHaveBeenCalledTimes(2)
    act(() => get.mock.calls[1]![1]({ code: 1 }))
    expect(screen.getByRole('status').textContent).toContain('Location access is turned off.')
  } finally {
    cleanup()
    view.mockRestore()
    if (secure) Object.defineProperty(window, 'isSecureContext', secure)
    else Reflect.deleteProperty(window, 'isSecureContext')
    if (geo) Object.defineProperty(navigator, 'geolocation', geo)
    else Reflect.deleteProperty(navigator, 'geolocation')
  }
})

it.each([true, false])(
  'shows the zoom control only in the desktop layout (mobile=%s)',
  (mobile) => {
    vi.stubGlobal('matchMedia', () => ({
      matches: mobile,
      addEventListener: vi.fn(),
      removeEventListener: vi.fn(),
    }))
    try {
      const ui = render(<MapView />)
      expect(Boolean(ui.container.querySelector('.leaflet-control-zoom'))).toBe(!mobile)
      expect(ui.getByRole('button', { name: 'Locate me' })).toBeTruthy()
    } finally {
      cleanup()
      vi.unstubAllGlobals()
    }
  }
)
