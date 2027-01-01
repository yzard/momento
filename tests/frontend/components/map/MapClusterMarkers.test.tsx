import { useAssetFixture } from '../../lib/mediaLoading/browserFixture'
import { useLayoutEffect, useRef } from 'react'
import { waitFor, cleanup, fireEvent, render } from '@testing-library/react'
import type { DivIcon } from 'leaflet'
import { afterEach, describe, expect, it, vi } from 'vitest'
import MapClusterMarkers from '../../../../src/frontend/components/map/MapClusterMarkers'
import type { MapCluster } from '../../../../src/frontend/hooks/useMapClusters'

vi.mock('../../../../src/frontend/api/media', () => ({
  mediaApi: { getThumbnailURL: (id: number) => `/media/${id}/thumbnail/tiny` },
}))
vi.mock('../../../../src/frontend/node_modules/react-leaflet/lib/index.js', () => ({
  Marker: function Marker({
    icon,
    position,
    eventHandlers,
  }: {
    icon: DivIcon
    position: number[]
    eventHandlers: { click: () => void }
  }) {
    const ref = useRef<HTMLDivElement>(null)
    useLayoutEffect(() => {
      ref.current?.replaceChildren(icon.options.html as HTMLElement)
    }, [icon])
    return (
      <div
        ref={ref}
        data-testid="marker"
        data-position={position.join(',')}
        onClick={eventHandlers.click}
      />
    )
  },
}))
afterEach(cleanup)

useAssetFixture()
describe('MapClusterMarkers', () => {
  it('uses the closest world copy after panning without changing the selected group', () => {
    const cluster: MapCluster = {
      geometry: { coordinates: [-74, 41] },
      properties: { representativeId: 93, cellId: 'r:14:93', count: 10196 },
    }
    const onClick = vi.fn()
    const markers = (centerLongitude: number) => (
      <MapClusterMarkers
        centerLongitude={centerLongitude}
        clusters={[cluster]}
        onClusterClick={onClick}
      />
    )
    const { getByTestId, rerender } = render(markers(260))
    const marker = getByTestId('marker')
    expect(marker.getAttribute('data-position')).toBe('41,286')
    rerender(markers(-420))
    expect(marker.getAttribute('data-position')).toBe('41,-434')
    fireEvent.click(marker)
    expect(onClick).toHaveBeenCalledWith(cluster)
  })

  it('reuses the marker and image across zoom levels while updating count, position and selection', async () => {
    const first: MapCluster = {
      geometry: { coordinates: [5, 52] },
      properties: { representativeId: 10, cellId: 'u4', count: 8 },
    }
    const onClick = vi.fn()
    const { container, getByTestId, rerender } = render(
      <MapClusterMarkers centerLongitude={0} clusters={[first]} onClusterClick={onClick} />
    )
    const marker = getByTestId('marker')
    await waitFor(() => expect(container.querySelector('img')?.src).toMatch(/^blob:/))
    const image = container.querySelector('img')
    expect(fetch).toHaveBeenCalledWith('/media/10/thumbnail/tiny', expect.anything())
    expect(container.querySelector('.map-marker__placeholder')).toBeNull()
    const next: MapCluster = {
      geometry: { coordinates: [5.1, 52.1] },
      properties: { representativeId: 10, cellId: 'u40:2', count: 4 },
    }
    rerender(<MapClusterMarkers centerLongitude={0} clusters={[next]} onClusterClick={onClick} />)
    expect(getByTestId('marker')).toBe(marker)
    expect(container.querySelector('img')).toBe(image)
    expect(container.querySelector('.map-marker__badge')?.textContent).toBe('4')
    expect(marker.getAttribute('data-position')).toBe('52.1,5.1')
    fireEvent.click(marker)
    expect(onClick).toHaveBeenLastCalledWith(next)
    rerender(
      <MapClusterMarkers
        centerLongitude={0}
        clusters={[{ ...next, properties: { ...next.properties, count: 1 } }]}
        onClusterClick={onClick}
      />
    )
    expect(container.querySelector('img')).toBe(image)
    expect(container.querySelector('.map-marker__badge')).toBeNull()
    rerender(
      <MapClusterMarkers
        centerLongitude={0}
        clusters={[{ ...next, properties: { ...next.properties, representativeId: 20 } }]}
        onClusterClick={onClick}
      />
    )
    expect(container.querySelector('img')).not.toBe(image)
    await waitFor(() =>
      expect(fetch).toHaveBeenCalledWith('/media/20/thumbnail/tiny', expect.anything())
    )
  })
})
