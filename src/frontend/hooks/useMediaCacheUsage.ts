import { useSyncExternalStore } from 'react'
import { mediaCache } from '../lib/mediaLoading/cache/mediaCache'
export function useMediaCacheUsage() {
  return useSyncExternalStore(mediaCache.subscribe, mediaCache.usageSnapshot)
}
