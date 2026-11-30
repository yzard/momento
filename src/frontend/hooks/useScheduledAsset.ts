import { useEffect, useState, useSyncExternalStore } from 'react'
import { scheduler, type Priority } from '../lib/mediaLoading/loadScheduler'
import type { Asset } from '../lib/mediaLoading/objectUrlCache'

// Marker and strip parents already restrict children to the visible window.
export function useScheduledAsset(path: string | null, priority: Priority) {
  const generation = useSyncExternalStore(scheduler.subscribe, scheduler.snapshot)
  const [loaded, setLoaded] = useState<{ path: string; url: string } | null>(null)
  useEffect(() => {
    if (!path) return
    const controller = new AbortController()
    let held: Asset | undefined
    void scheduler
      .load(path, priority, controller.signal)
      .then((asset) => {
        if (controller.signal.aborted) return asset.release()
        held = asset
        setLoaded({ path, url: asset.url })
      })
      .catch(() => undefined)
    return () => {
      controller.abort()
      held?.release()
    }
  }, [path, priority, generation])
  return loaded && loaded.path === path ? loaded.url : undefined
}
