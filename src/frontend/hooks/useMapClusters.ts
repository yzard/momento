import { MapTileCache } from '../lib/map/mapTileCache'
import { MAP_VERSION_RECHECK_MS, serverVersion } from '../lib/map/mapVersion'
import { mediaCache } from '../lib/mediaLoading/cache/mediaCache'
import { currentNamespace } from '../lib/mediaLoading/cache/namespace'
import { useMemo, useEffect, useState } from 'react'
import { useQuery } from '@tanstack/react-query'
import { mapApi, type BoundingBox, type MapClustersResponse } from '../api/map'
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
  const namespace = currentNamespace()
  const [cache, setCache] = useState<MapTileCache>()
  const [assembled, setAssembled] = useState<MapTileCache>()
  const [revision, setRevision] = useState(0)
  const [data, setData] = useState<MapClustersResponse>()
  const [isLoading, setLoading] = useState(false)
  const [error, setError] = useState<unknown>()
  useEffect(() => {
    setData(undefined)
    if (!namespace) {
      setCache(undefined)
      return
    }
    const next = new MapTileCache(namespace, mediaCache, mapApi.getClusters)
    next.onVersionChange = () => setRevision((n) => n + 1)
    setCache(next)
    return () => next.close()
  }, [namespace])
  useQuery({
    queryKey: [...queryKeys.mapVersion, namespace],
    enabled: !!cache && assembled === cache && !!namespace,
    queryFn: async ({ signal }) => {
      const changed = await cache!.check(() =>
        serverVersion(namespace!, () => mapApi.getVersion(signal))
      )
      if (changed || cache!.legacy) setRevision((n) => n + 1)
      return changed
    },
    refetchOnMount: 'always',
    staleTime: 0,
    refetchOnWindowFocus: (query) =>
      Date.now() - Math.max(query.state.dataUpdatedAt, query.state.errorUpdatedAt) >= 60_000,
    refetchInterval: MAP_VERSION_RECHECK_MS,
    retry: false,
  })
  useEffect(() => {
    if (!bounds || !cache) return
    let active = true
    setError(undefined)
    void cache
      .load(bounds, zoom, (next, pending) => {
        if (active) {
          setAssembled(cache)
          if (next) setData(next)
          setLoading(pending)
        }
      })
      .catch((reason) => {
        if (active) {
          setError(reason)
          setLoading(false)
        }
      })
    return () => {
      active = false
    }
  }, [bounds, zoom, cache, revision])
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
