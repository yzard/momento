import { useEffect, useState, useSyncExternalStore } from 'react'
import { scheduler, type Priority } from '../lib/mediaLoading/loadScheduler'
import { loadMediaAsset } from '../lib/mediaLoading/cache/loadMediaAsset'
import type { Rep, AssetRef } from '../lib/mediaLoading/cache/unitKey'
import type { Asset } from '../lib/mediaLoading/objectUrlCache'

// Marker and strip parents already restrict children to the visible window.
export function useScheduledAsset(
  path: string | null,
  priority: Priority,
  ref: AssetRef | null,
  rep: Rep,
  retry = 0,
  onError?: () => void
) {
  const face = ref != null && 'faceId' in ref
  const id = face ? ref.faceId : ref?.mediaId
  const version = face ? ref.cropVersion : ref?.assetVersion
  const generation = useSyncExternalStore(scheduler.subscribe, scheduler.snapshot)
  const [loaded, setLoaded] = useState<{
    path: string
    url: string
    version?: string | null
    retry: number
    generation: number
  } | null>(null)
  useEffect(() => {
    if (!path) {
      setLoaded(null)
      return
    }
    const controller = new AbortController()
    let held: Asset | undefined
    void loadMediaAsset({
      ref:
        id == null
          ? null
          : face && version != null
            ? { faceId: id, cropVersion: version }
            : { mediaId: id, assetVersion: version },
      url: path,
      rep,
      priority,
      signal: controller.signal,
    })
      .then((asset) => {
        if (controller.signal.aborted) return asset.release()
        held = asset
        setLoaded({ path, url: asset.url, version, retry, generation })
      })
      .catch((error: unknown) => {
        if (error instanceof DOMException && error.name === 'AbortError') return
        if (!controller.signal.aborted) onError?.()
      })
    return () => {
      controller.abort()
      held?.release()
    }
  }, [path, priority, generation, id, version, face, rep, retry, onError])
  return loaded &&
    loaded.path === path &&
    loaded.version === version &&
    loaded.retry === retry &&
    loaded.generation === generation
    ? loaded.url
    : undefined
}
