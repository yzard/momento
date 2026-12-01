export interface CacheUsage {
  bytes: number
  mediaItems: number
  faceCrops: number
  mapTiles: number
  budgetBytes: number
}
function size(bytes: number, limit: boolean) {
  const mib = bytes / 1048576
  if (mib >= 1024) return (mib / 1024).toFixed(limit && mib % 1024 === 0 ? 0 : 1) + ' GiB'
  return mib.toFixed(!limit && mib > 0 && mib < 10 ? 1 : 0) + ' MiB'
}
export function usageFormat(usage: CacheUsage, selectedBytes: number) {
  return {
    primary:
      size(usage.bytes, false) +
      ' / ' +
      size(usage.budgetBytes, true) +
      (usage.budgetBytes < selectedBytes ? ' (browser limit)' : ''),
    secondary:
      usage.mediaItems || usage.mapTiles || usage.faceCrops
        ? `${usage.mediaItems.toLocaleString()} media · ${usage.mapTiles.toLocaleString()} map tiles` +
          (usage.faceCrops ? ' · ' + usage.faceCrops.toLocaleString() + ' faces' : '')
        : 'No cached items',
  }
}
