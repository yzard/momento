import { useState } from 'react'
import ClusterMarker from './ClusterMarker'
import type { MapCluster } from '../../hooks/useMapClusters'

interface MapClusterMarkersProps {
  centerLongitude: number
  clusters: MapCluster[]
  onClusterClick: (cluster: MapCluster) => void
}

export default function MapClusterMarkers({
  centerLongitude,
  clusters,
  onClusterClick,
}: MapClusterMarkersProps) {
  const [selected, setSelected] = useState<number | null>(null)
  return (
    <>
      {clusters.map((cluster) => {
        const [longitude, latitude] = cluster.geometry.coordinates as [number, number]
        const { count, representativeId } = cluster.properties
        // Leaflet repeats tiles, but each marker needs an explicit world copy.
        const world = Math.round((centerLongitude - longitude) / 360)
        const clusterKey = representativeId ?? cluster.properties.cellId

        return (
          <ClusterMarker
            key={clusterKey}
            latitude={latitude}
            longitude={longitude + world * 360}
            count={count}
            representativeAssetVersion={cluster.properties.representativeAssetVersion}

            representativeId={representativeId}
            selected={selected === representativeId}
            onClick={() => {
              setSelected(representativeId)
              onClusterClick(cluster)
            }}
          />
        )
      })}
    </>
  )
}
