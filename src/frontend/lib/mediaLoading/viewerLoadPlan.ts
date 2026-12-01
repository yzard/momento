import { mediaApi } from '../../api/media'
import type { Priority } from './loadScheduler'
export function viewerLoadPlan(
  items: ReadonlyArray<{ id: number; mediaType: string; assetVersion?: string | null } | undefined>,
  focus: number,
  idle: boolean,
  metered: boolean
) {
  const plan: Array<{
    url: string
    priority: Priority
    ref: { mediaId: number; assetVersion?: string | null }
    rep: 'preview' | 'thumbnail'
  }> = []
  const item = items[focus]
  if (!item) return plan
  if (item.mediaType === 'image')
    plan.push({
      ref: { mediaId: item.id, assetVersion: item.assetVersion },
      rep: 'preview',
      url: mediaApi.getPreviewURL(item.id),
      priority: 0,
    })
  plan.push({
    ref: { mediaId: item.id, assetVersion: item.assetVersion },
    rep: 'thumbnail',
    url: mediaApi.getThumbnailURL(item.id, 'normal'),
    priority: 1,
  })
  const neighbors = [1, -1, 2, -2]
    .map((offset) => ({ offset, item: items[focus + offset] }))
    .filter(
      (
        n
      ): n is {
        offset: number
        item: { id: number; mediaType: string; assetVersion?: string | null }
      } => n.item !== undefined
    )
  for (const n of neighbors)
    plan.push({
      ref: { mediaId: n.item.id, assetVersion: n.item.assetVersion },
      rep: 'thumbnail',
      url: mediaApi.getThumbnailURL(n.item.id, 'normal'),
      priority: 3,
    })
  for (const n of neighbors)
    if (n.item.mediaType === 'image' && (Math.abs(n.offset) === 1 || (idle && !metered)))
      plan.push({
        ref: { mediaId: n.item.id, assetVersion: n.item.assetVersion },
        rep: 'preview',
        url: mediaApi.getPreviewURL(n.item.id),
        priority: 4,
      })
  return plan
}

export function viewerStripPlan(
  ids: readonly number[],
  versions: readonly (string | null | undefined)[],
  focus: number,
  radius = 12
) {
  const start = Math.max(0, focus - radius)
  return ids.slice(start, focus + radius + 1).map((id, index) => ({
    ref: { mediaId: id, assetVersion: versions[start + index] },
    url: mediaApi.getThumbnailURL(id, 'tiny'),
    priority: 3 as const,
    rep: 'tiny' as const,
  }))
}
