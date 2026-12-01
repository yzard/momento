import { scheduler, type Priority } from '../loadScheduler'
import type { Asset } from '../objectUrlCache'
import { previewLimit } from '../upgradePolicy'
import { mediaCache } from './mediaCache'
import { currentNamespace } from './namespace'
import { unitIdentity, type AssetRef, type Rep } from './unitKey'

export interface AssetRequest {
  ref: AssetRef | null
  rep: Rep
  url: string
  priority: Priority
  signal: AbortSignal
}
// Return memory hits synchronously so the viewer can pin the URL before its first paint.
export function resolveMediaAsset(
  { ref, rep, url, priority, signal }: AssetRequest,
  onMiss: () => void
): Asset | Promise<Asset> {
  signal.throwIfAborted()
  const namespace = currentNamespace()
  const unit = namespace && ref ? unitIdentity(namespace, ref) : null
  const key = unit ? unit.unitKey + '#' + rep : url
  const tier = scheduler.tier(priority)
  const hit = tier.acquire(key)
  if (hit) {
    if (unit) mediaCache.touch(unit.unitKey)
    if (priority === 5 && hit.size > previewLimit) {
      hit.release()
      throw Error('Preview exceeds tile allowance')
    }
    return hit
  }
  const download = () => {
    onMiss()
    return scheduler.load(url, priority, signal, unit ? { key, unit, rep } : undefined)
  }
  if (!unit) return download()
  const generation = scheduler.snapshot()
  return mediaCache.read(unit.unitKey, rep).then((blob) => {
    signal.throwIfAborted()
    if (namespace !== currentNamespace() || !scheduler.canResume(generation, url))
      throw new DOMException('Load cancelled', 'AbortError')
    if (!blob) return download()
    if (priority === 5 && blob.size > previewLimit) throw Error('Preview exceeds tile allowance')
    return tier.publish(key, blob)
  })
}

export async function loadMediaAsset(request: AssetRequest) {
  return resolveMediaAsset(request, () => {})
}
