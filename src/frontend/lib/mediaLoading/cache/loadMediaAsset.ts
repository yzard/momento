import { scheduler, type Priority } from '../loadScheduler'
import { previewLimit } from '../upgradePolicy'
import { mediaCache } from './mediaCache'
import { currentNamespace } from './namespace'
import { unitIdentity, type MediaRef, type Rep } from './unitKey'

export interface AssetRequest {
  ref: MediaRef | null
  rep: Rep
  url: string
  priority: Priority
  signal: AbortSignal
}
export async function loadMediaAsset({ ref, rep, url, priority, signal }: AssetRequest) {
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
  if (!unit) return scheduler.load(url, priority, signal)
  const generation = scheduler.snapshot()
  const blob = await mediaCache.read(unit.unitKey, rep)
  signal.throwIfAborted()
  if (namespace !== currentNamespace() || !scheduler.canResume(generation, url))
    throw new DOMException('Load cancelled', 'AbortError')
  if (blob) {
    if (priority === 5 && blob.size > previewLimit) throw Error('Preview exceeds tile allowance')
    return tier.publish(key, blob)
  }
  return scheduler.load(url, priority, signal, { key, unit, rep })
}
