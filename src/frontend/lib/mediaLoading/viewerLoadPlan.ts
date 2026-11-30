import { mediaApi } from '../../api/media'
import type { Priority } from './loadScheduler'
export function viewerLoadPlan(
  items: ReadonlyArray<{ id: number; mediaType: string } | undefined>,
  focus: number,
  idle: boolean,
  metered: boolean
) {
  const plan: Array<{ url: string; priority: Priority }> = []
  const item = items[focus]
  if (!item) return plan
  if (item.mediaType === 'image') plan.push({ url: mediaApi.getPreviewURL(item.id), priority: 0 })
  plan.push({ url: mediaApi.getThumbnailURL(item.id, 'normal'), priority: 1 })
  const neighbors = [1, -1, 2, -2]
    .map((offset) => ({ offset, item: items[focus + offset] }))
    .filter(
      (n): n is { offset: number; item: { id: number; mediaType: string } } => n.item !== undefined
    )
  for (const n of neighbors)
    plan.push({ url: mediaApi.getThumbnailURL(n.item.id, 'normal'), priority: 3 })
  for (const n of neighbors)
    if (n.item.mediaType === 'image' && (Math.abs(n.offset) === 1 || (idle && !metered)))
      plan.push({ url: mediaApi.getPreviewURL(n.item.id), priority: 4 })
  return plan
}
