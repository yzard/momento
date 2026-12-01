import { useMobileLayout } from '../../hooks/useMobileLayout'
import { MAP_DEBOUNCE_MS } from '../../lib/map/tileGrid'
import { useCallback, useEffect, useRef, useState } from 'react'
import { useCurrentLocation } from '../../hooks/useCurrentLocation'
import {
  Circle,
  CircleMarker,
  Pane,
  MapContainer,
  ZoomControl,
  TileLayer,
  useMap,
  useMapEvents,
} from 'react-leaflet'
import type { LatLngTuple } from 'leaflet'
import 'leaflet/dist/leaflet.css'
import MapClusterMarkers from './MapClusterMarkers'
import { useMapClusters, type MapCluster } from '../../hooks/useMapClusters'
import { normalizeMapBounds, type BoundingBox } from '../../api/map'
import GlassSurface from '../ui/GlassSurface'
import { Loader2 } from 'lucide-react'

const VIEWPORT_STORAGE_KEY = 'map_viewport'
const OPENSTREETMAP_TILE_URL = 'https://tile.openstreetmap.org/{z}/{x}/{y}.png'
const OPENSTREETMAP_ATTRIBUTION =
  '&copy; <a href="https://www.openstreetmap.org/copyright">OpenStreetMap</a> contributors'

interface SavedViewport {
  center: LatLngTuple
  zoom: number
}

function getSavedViewport(): SavedViewport | null {
  const storedViewport = sessionStorage.getItem(VIEWPORT_STORAGE_KEY)
  if (!storedViewport) return null
  try {
    return JSON.parse(storedViewport) as SavedViewport
  } catch (error) {
    if (error instanceof SyntaxError) return null
    throw error
  }
}

function MapViewportPersistence() {
  const map = useMapEvents({
    moveend: () => {
      const center = map.getCenter()
      const zoom = map.getZoom()
      const viewport: SavedViewport = {
        center: [center.lat, center.lng],
        zoom,
      }
      sessionStorage.setItem(VIEWPORT_STORAGE_KEY, JSON.stringify(viewport))
    },
  })
  return null
}

function LocationOverlay({
  fix,
  moved,
}: {
  fix: GeolocationCoordinates | null
  moved: React.MutableRefObject<boolean>
}) {
  const centering = useRef(false)
  const centered = useRef<GeolocationCoordinates | null>(null)
  const trackMovement = () => {
    if (!centering.current) moved.current = true
  }
  const map = useMapEvents({
    dragstart: trackMovement,
    movestart: trackMovement,
    zoomstart: trackMovement,
  })
  useEffect(() => {
    if (!fix || fix === centered.current || moved.current) return
    centered.current = fix
    centering.current = true
    try {
      map.setView([fix.latitude, fix.longitude], Math.max(12, map.getZoom()), { animate: false })
    } finally {
      centering.current = false
    }
  }, [fix, map, moved])
  if (!fix) return null
  const center: LatLngTuple = [fix.latitude, fix.longitude]
  return (
    <Pane name="device-location" style={{ zIndex: 420, pointerEvents: 'none' }}>
      <Circle
        center={center}
        radius={fix.accuracy}
        interactive={false}
        pathOptions={{ color: '#2580db', weight: 1 }}
      />
      <CircleMarker
        center={center}
        radius={6}
        interactive={false}
        pathOptions={{ color: '#fff', fillColor: '#2580db', fillOpacity: 1, weight: 2 }}
      />
    </Pane>
  )
}

interface MapViewProps {
  onPhotoClick?: (mediaId: number, assetVersion: string | null | undefined) => void
  onClusterClick?: (payload: {
    bounds: BoundingBox
    geohashPrefixes: string[]
    representativeId?: number | null
  }) => void
}

interface MapViewportUpdate {
  bounds: BoundingBox
  zoom: number
}

function MapViewportTracker({
  onViewportChange,
}: {
  onViewportChange: (update: MapViewportUpdate) => void
}) {
  const viewportUpdateTimeoutReference = useRef<number | null>(null)
  const map = useMap()
  const scheduleViewportUpdate = useCallback(() => {
    if (viewportUpdateTimeoutReference.current) {
      window.clearTimeout(viewportUpdateTimeoutReference.current)
    }
    viewportUpdateTimeoutReference.current = window.setTimeout(() => {
      const mapBounds = map.getBounds()
      onViewportChange({
        bounds: normalizeMapBounds({
          north: mapBounds.getNorth(),
          south: mapBounds.getSouth(),
          east: mapBounds.getEast(),
          west: mapBounds.getWest(),
        }),
        zoom: map.getZoom(),
      })
    }, MAP_DEBOUNCE_MS)
  }, [map, onViewportChange])

  useMapEvents({ moveend: scheduleViewportUpdate, zoomend: scheduleViewportUpdate })

  useEffect(() => {
    scheduleViewportUpdate()

    return () => {
      if (viewportUpdateTimeoutReference.current) {
        window.clearTimeout(viewportUpdateTimeoutReference.current)
      }
    }
  }, [scheduleViewportUpdate])

  return null
}

export default function MapView({ onPhotoClick, onClusterClick }: MapViewProps) {
  const mobile = useMobileLayout()
  const location = useCurrentLocation()
  const moved = useRef(false)
  const savedViewport = getSavedViewport()
  const initialCenter: LatLngTuple = savedViewport?.center ?? [0, 0]
  const initialZoom = savedViewport?.zoom ?? 2
  const [bounds, setBounds] = useState<BoundingBox | null>(null)
  const [clusterDataZoom, setClusterDataZoom] = useState(initialZoom)
  const { clusters, isLoading, error } = useMapClusters({
    bounds,
    zoom: clusterDataZoom,
  })

  const handleViewportChange = useCallback(
    ({ bounds: nextBounds, zoom: nextZoom }: MapViewportUpdate) => {
      setBounds(nextBounds)
      setClusterDataZoom(nextZoom)
    },
    []
  )

  const handleClusterClick = (cluster: MapCluster) => {
    const { count, representativeId, cellId } = cluster.properties

    if (count > 1 && cellId && bounds) {
      onClusterClick?.({ bounds, geohashPrefixes: [cellId], representativeId })
      return
    }

    if (!representativeId) return
    onPhotoClick?.(representativeId, cluster.properties.representativeAssetVersion)
  }

  if (error && !clusters.length) {
    return (
      <div className="flex flex-col items-center justify-center h-full text-destructive gap-3">
        <p className="font-semibold">Failed to load map data</p>
        <button
          type="button"
          onClick={() => window.location.reload()}
          className="text-sm underline decoration-destructive/50 underline-offset-4 hover:decoration-destructive"
        >
          Retry
        </button>
      </div>
    )
  }

  return (
    <div className="hairline relative m-6 flex-1 w-full overflow-hidden rounded-md bg-card">
      <MapContainer
        center={initialCenter}
        zoom={initialZoom}
        zoomControl={false}
        zoomAnimation
        markerZoomAnimation
        fadeAnimation
        style={{ height: '100%', width: '100%' }}
      >
        {!mobile && <ZoomControl position="topleft" />}
        <MapViewportPersistence />
        <LocationOverlay fix={location.fix} moved={moved} />
        <MapViewportTracker onViewportChange={handleViewportChange} />
        <TileLayer
          attribution={OPENSTREETMAP_ATTRIBUTION}
          detectRetina
          maxZoom={19}
          referrerPolicy="origin"
          url={OPENSTREETMAP_TILE_URL}
        />
        <MapClusterMarkers clusters={clusters} onClusterClick={handleClusterClick} />
      </MapContainer>
      <div className="absolute bottom-5 left-3 z-[1000]">
        <button
          className="rounded bg-card p-2"
          onClick={() => {
            moved.current = false
            location.locate()
          }}
        >
          Locate me
        </button>
        {location.denied && (
          <p role="status" className="bg-card p-1">
            Location access is turned off.
          </p>
        )}
      </div>
      {isLoading && (
        <div className="pointer-events-none absolute inset-0 z-chrome flex items-center justify-center">
          <GlassSurface
            material="chrome"
            className="flex items-center gap-3 rounded-full px-4 py-2.5 shadow-float"
          >
            <Loader2 className="h-4 w-4 animate-spin glass-foreground" aria-hidden="true" />
            <p className="text-callout font-medium glass-foreground">Loading map data...</p>
          </GlassSurface>
        </div>
      )}
    </div>
  )
}
