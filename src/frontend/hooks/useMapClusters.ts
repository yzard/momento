import { useMemo } from 'react'
import { keepPreviousData, useQuery } from '@tanstack/react-query'
import { mapApi, type BoundingBox } from '../api/map'
import { queryKeys } from '../lib/queryKeys'

interface UseMapClustersProps {
  bounds: BoundingBox | null
  zoom: number
}

export interface MapCluster {
  geometry: { coordinates: [number, number] }
  properties: {
    count: number
    representativeAssetVersion?: string | null
    representativeId: number
    cellId: string
  }
}

export function useMapClusters({ bounds, zoom }: UseMapClustersProps) {
  const { data, isLoading, error } = useQuery({
    queryKey: queryKeys.mapClusters.viewport(bounds, zoom),
    queryFn: () => {
      if (!bounds) return { clusters: [], totalCount: 0 }
      return mapApi.getClusters(bounds, zoom)
    },
    enabled: !!bounds,
    placeholderData: keepPreviousData,
    staleTime: 30_000,
    gcTime: 10 * 60_000,
  })
  // Server centers are based on the user's entire library. Never recluster a viewport subset.
  const clusters = useMemo<MapCluster[]>(
    () =>
      data?.clusters.map((cluster) => ({
        geometry: { coordinates: [cluster.lng, cluster.lat] },
        properties: {
          count: cluster.count,
          representativeAssetVersion: cluster.representativeAssetVersion,
          representativeId: cluster.representativeId,
          cellId: cluster.id,
        },
      })) ?? [],
    [data]
  )
  return { clusters, isLoading, totalCount: data?.totalCount ?? 0, error }
}
