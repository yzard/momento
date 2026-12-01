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
type AssetLocation = Omit<AssetRequest, 'signal'>

function assetKey({ ref, rep, url }: AssetLocation) {
  const namespace = currentNamespace()
  const unit = namespace && ref ? unitIdentity(namespace, ref) : null
  return {
    namespace,
    unit,
    key: unit ? unit.unitKey + '#' + rep : url,
    normalKey: unit && rep === 'tiny' ? unit.unitKey + '#thumbnail' : null,
  }
}

export function peekMediaAsset(request: AssetLocation) {
  const { key, normalKey } = assetKey(request)
  const tier = scheduler.tier(request.priority)
  return tier.peek(key) ?? (normalKey ? tier.peek(normalKey) : undefined)
}

// A synchronous hit lets the viewer pin its URL before the first paint.
export function resolveMediaAsset(
  request: AssetRequest,
  onMiss: () => void
): Asset | Promise<Asset> {
  const { rep, url, priority, signal } = request
  signal.throwIfAborted()
  const { namespace, unit, key, normalKey } = assetKey(request)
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
  const local = async () => {
    const primary = await mediaCache.read(unit.unitKey, rep)
    const fallback = !primary && normalKey ? await mediaCache.read(unit.unitKey, 'thumbnail') : null
    signal.throwIfAborted()
    if (namespace !== currentNamespace() || !scheduler.canResume(generation, url))
      throw new DOMException('Load cancelled', 'AbortError')
    if (!primary && normalKey) {
      const normal = tier.acquire(normalKey)
      if (normal) return normal
    }
    const blob = primary ?? fallback
    if (!blob) return download()
    if (priority === 5 && blob.size > previewLimit) throw Error('Preview exceeds tile allowance')
    return tier.publish(key, blob)
  }
  return local()
}

export async function loadMediaAsset(request: AssetRequest) {
  return resolveMediaAsset(request, () => {})
}
