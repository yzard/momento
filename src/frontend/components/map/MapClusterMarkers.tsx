import { useState } from 'react'
import ClusterMarker from './ClusterMarker'
import type { MapCluster } from '../../hooks/useMapClusters'

interface MapClusterMarkersProps {
  clusters: MapCluster[]
  onClusterClick: (cluster: MapCluster) => void
}

export default function MapClusterMarkers({ clusters, onClusterClick }: MapClusterMarkersProps) {
  const [selected, setSelected] = useState<number | null>(null)
  return (
    <>
      {clusters.map((cluster) => {
        const [longitude, latitude] = cluster.geometry.coordinates as [number, number]
        const { count, representativeId } = cluster.properties
        const clusterKey = representativeId ?? cluster.properties.cellId

        return (
          <ClusterMarker
            key={clusterKey}
            latitude={latitude}
            longitude={longitude}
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
