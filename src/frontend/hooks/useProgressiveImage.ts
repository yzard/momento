import { useEffect, useLayoutEffect, useRef, useState, useSyncExternalStore } from 'react'
import { scheduler, type Priority } from '../lib/mediaLoading/loadScheduler'
import { resolveMediaAsset } from '../lib/mediaLoading/cache/loadMediaAsset'
import { allowUpgrade } from '../lib/mediaLoading/upgradePolicy'
import { thumbnailSize } from '../lib/mediaLoading/loadSession'
import type { Asset } from '../lib/mediaLoading/objectUrlCache'

export function useProgressiveImage<E extends HTMLElement>({
  mediaId,
  assetVersion,
  variants: { thumbnail, preview },
  priority,
  rootMargin,
}: {
  mediaId: number | string
  assetVersion?: string | null
  variants: { thumbnail: string | null; preview: string | null }
  priority: Priority
  rootMargin: string
}) {
  const targetRef = useRef<E>(null)
  const [visible, setVisible] = useState(false)
  const focused = priority === 1
  const generation = useSyncExternalStore(scheduler.subscribe, scheduler.snapshot)
  const [images, setImages] = useState<{
    mediaId: number | string
    assetVersion?: string | null
    thumbnailUrl?: string
    previewFailed?: boolean
    previewUrl?: string
    state: string
  }>({ mediaId, assetVersion, state: 'pending' })
  useEffect(() => {
    const node = targetRef.current
    if (!node || focused) return
    const observer = new IntersectionObserver(
      (entries) => setVisible(Boolean(entries[0]?.isIntersecting)),
      { rootMargin }
    )
    observer.observe(node)
    return () => observer.disconnect()
  }, [rootMargin, focused, thumbnail])
  useLayoutEffect(() => {
    if (!focused && !visible) return
    const controller = new AbortController()
    const held: Asset[] = []
    let timer: ReturnType<typeof setTimeout>
    setImages({ mediaId, assetVersion, state: 'pending' })
    const load = async (path: string, p: Priority, large: boolean) => {
      let miss = false
      const result = resolveMediaAsset(
        {
          ref: typeof mediaId === 'number' ? { mediaId, assetVersion } : null,
          url: path,
          rep: large ? 'preview' : 'thumbnail',
          priority: p,
          signal: controller.signal,
        },
        () => {
          miss = true
          if (focused && large) startThumbnail()
        }
      )
      const asset = result instanceof Promise ? await result : result
      if (controller.signal.aborted) {
        asset.release()
        return
      }
      held.push(asset)
      if (large && (!focused || miss)) {
        const img = new Image()
        img.src = asset.url
        await img.decode()
      }
      if (!controller.signal.aborted)
        setImages((prev) => ({
          ...prev,
          mediaId,
          [large ? 'previewUrl' : 'thumbnailUrl']: asset.url,
          state: 'ready',
        }))
    }
    const upgrade = () => {
      clearTimeout(timer)
      timer = setTimeout(() => {
        const node = targetRef.current
        if (
          node &&
          preview &&
          allowUpgrade(
            Math.max(node.clientWidth, node.clientHeight) * window.devicePixelRatio,
            thumbnailSize
          )
        ) {
          window.removeEventListener('scroll', upgrade, true)
          void load(preview, 5, true).catch(() => undefined)
        }
      }, 300)
    }
    let scrolling = false
    let failed = 0
    const expected = Number(Boolean(thumbnail)) + Number(focused && Boolean(preview))
    const failure = () => {
      if (!controller.signal.aborted && ++failed === expected)
        setImages((prev) => ({ ...prev, state: 'error' }))
    }
    function startThumbnail() {
      if (thumbnail)
        void load(thumbnail, priority, false)
          .then(() => {
            if (!focused && preview && !controller.signal.aborted) {
              upgrade()
              scrolling = true
              window.addEventListener('scroll', upgrade, true)
            }
          })
          .catch(failure)
    }
    if (focused && preview)
      void load(preview, 0, true).catch(() => {
        if (!controller.signal.aborted) setImages((prev) => ({ ...prev, previewFailed: true }))
        failure()
      })
    else startThumbnail()
    return () => {
      controller.abort()
      clearTimeout(timer)
      if (scrolling) window.removeEventListener('scroll', upgrade, true)
      held.forEach((a) => a.release())
    }
  }, [mediaId, assetVersion, thumbnail, preview, priority, visible, focused, generation])
  return {
    targetRef,
    previewFailed:
      images.mediaId === mediaId && images.assetVersion === assetVersion && images.previewFailed,
    thumbnailUrl:
      images.mediaId === mediaId && images.assetVersion === assetVersion
        ? images.thumbnailUrl
        : null,
    previewUrl:
      images.mediaId === mediaId && images.assetVersion === assetVersion ? images.previewUrl : null,
    state: images.state,
  }
}
