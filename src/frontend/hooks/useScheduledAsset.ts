import { useLayoutEffect, useMemo, useRef, useState } from 'react'
import { scheduler, type Priority } from '../lib/mediaLoading/loadScheduler'
import { peekMediaAsset, resolveMediaAsset } from '../lib/mediaLoading/cache/loadMediaAsset'
import type { Rep, AssetRef } from '../lib/mediaLoading/cache/unitKey'
import type { Asset } from '../lib/mediaLoading/objectUrlCache'

import { currentNamespace } from '../lib/mediaLoading/cache/namespace'

export function useScheduledAsset(
  path: string | null,
  priority: Priority,
  ref: AssetRef | null,
  rep: Rep,
  retry = 0,
  onError?: () => void,
  allowLoad = true
) {
  const face = ref != null && 'faceId' in ref
  const id = face ? ref.faceId : ref?.mediaId
  const version = (face ? ref.cropVersion : ref?.assetVersion) ?? null
  const namespace = currentNamespace()
  const identity = useMemo(
    () => ({
      namespace,
      retry,
      request: path && {
        ref:
          id == null
            ? null
            : face && version != null
              ? { faceId: id, cropVersion: version }
              : { mediaId: id, assetVersion: version },
        url: path,
        rep,
        priority,
      },
    }),
    [namespace, retry, path, id, face, version, rep, priority]
  )
  const [attempt, retryCancelled] = useState(0)
  const [loaded, setLoaded] = useState<{ identity: typeof identity; url: string } | null>(null)
  const held = useRef<Asset | null>(null)
  const errorHandler = useRef(onError)
  errorHandler.current = onError
  useLayoutEffect(
    () => () => {
      held.current?.release()
      held.current = null
    },
    [identity]
  )

  useLayoutEffect(() => {
    if (!identity.request || held.current || !allowLoad) return
    const controller = new AbortController()
    const started = scheduler.snapshot()
    let cancelled = false
    const retryIfObsolete = () => {
      if (cancelled && started !== scheduler.snapshot()) {
        cancelled = false
        retryCancelled((value) => value + 1)
      }
    }
    const unsubscribe = scheduler.subscribe(retryIfObsolete)
    const accept = (asset: Asset) => {
      if (controller.signal.aborted) return asset.release()
      held.current = asset
      setLoaded({ identity, url: asset.url })
    }
    const reject = (error: unknown) => {
      if (controller.signal.aborted) return
      if (error instanceof DOMException && error.name === 'AbortError') {
        cancelled = true
        retryIfObsolete()
      } else errorHandler.current?.()
    }
    try {
      const result = resolveMediaAsset({ ...identity.request, signal: controller.signal }, () => {})
      if (result instanceof Promise) void result.then(accept, reject)
      else accept(result)
    } catch (error) {
      reject(error)
    }
    return () => {
      unsubscribe()
      controller.abort()
    }
  }, [identity, allowLoad, attempt])

  return loaded?.identity === identity
    ? loaded.url
    : identity.request
      ? peekMediaAsset(identity.request)
      : undefined
}
