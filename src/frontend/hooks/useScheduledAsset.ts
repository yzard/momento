import { useEffect, useState, useSyncExternalStore } from 'react'
import { scheduler, type Priority } from '../lib/mediaLoading/loadScheduler'
import { loadMediaAsset } from '../lib/mediaLoading/cache/loadMediaAsset'
import type { Rep } from '../lib/mediaLoading/cache/unitKey'
import type { Asset } from '../lib/mediaLoading/objectUrlCache'

// Marker and strip parents already restrict children to the visible window.
export function useScheduledAsset(
  path: string | null,
  priority: Priority,
  mediaId: number | null,
  assetVersion: string | null | undefined,
  rep: Rep
) {
  const generation = useSyncExternalStore(scheduler.subscribe, scheduler.snapshot)
  const [loaded, setLoaded] = useState<{
    path: string
    url: string
    assetVersion?: string | null
  } | null>(null)
  useEffect(() => {
    if (!path) return
    const controller = new AbortController()
    let held: Asset | undefined
    void loadMediaAsset({
      ref: mediaId == null ? null : { mediaId, assetVersion },
      url: path,
      rep,
      priority,
      signal: controller.signal,
    })
      .then((asset) => {
        if (controller.signal.aborted) return asset.release()
        held = asset
        setLoaded({ path, url: asset.url, assetVersion })
      })
      .catch(() => undefined)
    return () => {
      controller.abort()
      held?.release()
    }
  }, [path, priority, generation, mediaId, assetVersion, rep])
  return loaded && loaded.path === path && loaded.assetVersion === assetVersion
    ? loaded.url
    : undefined
}
