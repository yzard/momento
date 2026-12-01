import {
  useCallback,
  useEffect,
  useLayoutEffect,
  useRef,
  useState,
  type CSSProperties,
  type KeyboardEvent as ReactKeyboardEvent,
  type MouseEvent as ReactMouseEvent,
  type RefObject,
} from 'react'
import { createPortal } from 'react-dom'
import { ChevronLeft, ChevronRight, Download, Info, Loader2 } from 'lucide-react'
import { useLocation } from 'react-router-dom'

import { mediaApi } from '../../api/media'
import type { Media } from '../../api/types'
import { useMediaStreamURL } from '../../hooks/useMediaStreamURL'
import { cn } from '../../lib/utils'
import Button from '../ui/Button'
import { FloatingButton, FloatingSurface } from '../ui/FloatingGlass'
import { MediaDetails } from './MediaDetails'
import { useProgressiveImage } from '../../hooks/useProgressiveImage'
import { scheduler } from '../../lib/mediaLoading/loadScheduler'
import { loadMediaAsset } from '../../lib/mediaLoading/cache/loadMediaAsset'
import { viewerLoadPlan, viewerStripPlan } from '../../lib/mediaLoading/viewerLoadPlan'
import { metered } from '../../lib/mediaLoading/upgradePolicy'
import { ThumbnailStrip } from './ThumbnailStrip'

interface LightboxProps {
  manageHistory: boolean
  versions?: readonly (string | null | undefined)[]
  mediaIds: number[]
  currentIndex: number
  onClose: () => void
  onIndexChange: (index: number) => void
}

const ZOOM_SCALE = 2
const CHROME_AUTO_HIDE_MS = 3000

function viewerTitle(media: Media | undefined) {
  const place = [media?.locationCity, media?.locationState, media?.locationCountry]
    .find((value) => value?.trim())
    ?.trim()
  const stamp = media?.dateTaken || media?.createdAt
  const date = stamp ? new Date(stamp) : null
  const valid = date && Number.isFinite(date.getTime())
  const day = valid
    ? date.toLocaleDateString('en-US', { month: 'short', day: 'numeric', year: 'numeric' })
    : 'Unknown date'
  const time = valid ? date.toLocaleTimeString('en-US', { hour: 'numeric', minute: '2-digit' }) : ''
  return { title: place || day, subtitle: place ? [day, time].filter(Boolean).join('  ') : time }
}

function DownloadOriginal({ media }: { media: Media }) {
  const [isDownloading, setIsDownloading] = useState(false)
  const [error, setError] = useState(false)
  const download = async () => {
    setIsDownloading(true)
    setError(false)
    try {
      const url = await mediaApi.getFileStreamURL(media.id, 'original')
      const link = document.createElement('a')
      link.href = url
      link.download = media.originalFilename
      document.body.appendChild(link)
      link.click()
      link.remove()
    } catch {
      setError(true)
    } finally {
      setIsDownloading(false)
    }
  }
  return (
    <div className="mb-4">
      <Button
        variant="tinted"
        icon={<Download className="h-4 w-4" />}
        loading={isDownloading}
        onClick={() => void download()}
      >
        {isDownloading ? 'Preparing download…' : 'Download original'}
      </Button>
      {error && (
        <p role="alert" className="mt-2 text-callout text-destructive">
          Unable to download original. Please try again.
        </p>
      )}
    </div>
  )
}

function useLightboxHistory(onClose: () => void, manageHistory: boolean): () => void {
  const location = useLocation()
  const hasClosedRef = useRef(false)
  const closeRef = useRef(onClose)
  closeRef.current = onClose

  useEffect(() => {
    if (!manageHistory) return
    hasClosedRef.current = false
    window.history.pushState(
      { ...window.history.state, lightbox: true, path: location.pathname },
      ''
    )
    const handlePopState = () => {
      if (hasClosedRef.current) return
      hasClosedRef.current = true
      closeRef.current()
    }
    window.addEventListener('popstate', handlePopState)
    return () => window.removeEventListener('popstate', handlePopState)
  }, [location.pathname, manageHistory])

  return useCallback(() => {
    if (!manageHistory) {
      onClose()
      return
    }
    if (hasClosedRef.current) return
    hasClosedRef.current = true
    window.history.back()
    onClose()
  }, [onClose, manageHistory])
}

function useLightboxMedia(
  mediaIds: number[],
  versions: LightboxProps['versions'],
  currentIndex: number,
  onIndexChange: (index: number) => void
) {
  const safeIndex = Math.max(0, Math.min(currentIndex, mediaIds.length - 1))
  const mediaId = mediaIds[safeIndex]
  const known = useRef(new Map<number, string | null>())
  useLayoutEffect(() => {
    versions?.forEach((version, index) => {
      const id = mediaIds[index]
      if (id !== undefined && version !== undefined) known.current.set(id, version)
    })
  }, [mediaIds, versions])
  const stripStart = Math.max(0, safeIndex - 12)
  const stripWindow = mediaIds.slice(stripStart, safeIndex + 13).join(',')
  const stripFocus = safeIndex - stripStart
  const [result, setResult] = useState<{
    id: number
    media: Media | undefined
    startNeighbors?: () => void
  } | null>(null)
  const [retryAttempt, setRetryAttempt] = useState(0)

  useEffect(() => () => scheduler.beginGeneration(), [])
  const windowKey = mediaIds.slice(Math.max(0, safeIndex - 2), safeIndex + 3).join(',')
  useEffect(() => {
    const controller = new AbortController()
    setResult(null)
    if (mediaId === undefined) return
    const ids = windowKey.split(',').map(Number)
    const keep = new Set(
      ids.flatMap((id) => [mediaApi.getPreviewURL(id), mediaApi.getThumbnailURL(id, 'normal')])
    )
    const stripIds = stripWindow.split(',').map(Number)
    for (const id of stripIds) keep.add(mediaApi.getThumbnailURL(id, 'tiny'))
    scheduler.beginGeneration(keep)
    let idleTimer: ReturnType<typeof setTimeout>
    void mediaApi
      .getBatch(ids, controller.signal)
      .then((items) => {
        if (controller.signal.aborted) return
        for (const item of items) {
          known.current.set(item.id, item.assetVersion ?? null)
        }
        const media = items.find((item) => item.id === mediaId)
        const ordered = ids.map((id) => items.find((item) => item.id === id))
        const focus = ids.indexOf(mediaId)
        const load = (
          entry:
            ReturnType<typeof viewerLoadPlan>[number] | ReturnType<typeof viewerStripPlan>[number]
        ) =>
          loadMediaAsset({ ...entry, signal: controller.signal })
            .then((a) => a.release())
            .catch(() => undefined)
        const plan = viewerLoadPlan(ordered, focus, false, metered())
        plan.filter((e) => e.priority === 3).forEach((e) => void load(e))
        const startNeighbors = () => {
          if (controller.signal.aborted || idleTimer !== undefined) return
          const strip = viewerStripPlan(
            stripIds,
            stripIds.map((id) => known.current.get(id)),
            stripFocus
          )
          for (const entry of strip) {
            if (entry.ref.mediaId !== mediaId || media) void load(entry)
          }
          plan.filter((e) => e.priority === 4).forEach((e) => void load(e))
          idleTimer = setTimeout(
            () =>
              viewerLoadPlan(ordered, focus, true, metered())
                .filter((e) => e.priority === 4 && !plan.some((v) => v.url === e.url))
                .forEach((e) => void load(e)),
            1000
          )
        }
        setResult({ id: mediaId, media, startNeighbors })
        if (media?.mediaType !== 'image') startNeighbors()
      })
      .catch(() => {
        if (controller.signal.aborted) return
        setResult({ id: mediaId, media: undefined })
      })
    return () => {
      controller.abort()
      clearTimeout(idleTimer)
    }
  }, [mediaId, windowKey, retryAttempt, stripWindow, stripFocus])

  useEffect(() => {
    if (mediaIds.length > 0 && currentIndex !== safeIndex) onIndexChange(safeIndex)
  }, [currentIndex, mediaIds.length, safeIndex, onIndexChange])

  const currentResult = result?.id === mediaId ? result : null
  return {
    versions: mediaIds.map((id, i) => known.current.get(id) ?? versions?.[i]),
    currentMedia: currentResult?.media,
    startNeighbors: currentResult?.startNeighbors,
    safeIndex,
    isLoading: mediaId !== undefined && currentResult === null,
    retry: () => setRetryAttempt((attempt) => attempt + 1),
  }
}

function useChromeAutoHide(isVideo: boolean, isVideoPaused: boolean) {
  const [chromeVisible, setChromeVisible] = useState(true)
  const [hasFocusedControl, setHasFocusedControl] = useState(false)
  const hideTimerRef = useRef<ReturnType<typeof setTimeout> | null>(null)

  const clearHideTimer = useCallback(() => {
    if (hideTimerRef.current) {
      clearTimeout(hideTimerRef.current)
      hideTimerRef.current = null
    }
  }, [])

  const scheduleHide = useCallback(() => {
    clearHideTimer()
    if (hasFocusedControl || (isVideo && isVideoPaused)) return
    hideTimerRef.current = setTimeout(() => {
      setChromeVisible(false)
    }, CHROME_AUTO_HIDE_MS)
  }, [clearHideTimer, hasFocusedControl, isVideo, isVideoPaused])

  const revealChrome = useCallback(() => {
    setChromeVisible(true)
    scheduleHide()
  }, [scheduleHide])

  useEffect(() => {
    if (hasFocusedControl || (isVideo && isVideoPaused)) {
      clearHideTimer()
      setChromeVisible(true)
      return
    }
    scheduleHide()
    return clearHideTimer
  }, [clearHideTimer, hasFocusedControl, isVideo, isVideoPaused, scheduleHide])

  return {
    chromeVisible,
    revealChrome,
    setHasFocusedControl,
  }
}

function useImageZoom(mediaId: number | undefined) {
  const [isZoomed, setIsZoomed] = useState(false)
  const [offset, setOffset] = useState({ x: 0, y: 0 })
  const [isDragging, setIsDragging] = useState(false)
  const dragStart = useRef({ x: 0, y: 0 })
  const offsetStart = useRef({ x: 0, y: 0 })

  useEffect(() => {
    setIsZoomed(false)
    setOffset({ x: 0, y: 0 })
    setIsDragging(false)
  }, [mediaId])

  const toggleZoom = () =>
    setIsZoomed((current) => {
      if (current) setOffset({ x: 0, y: 0 })
      return !current
    })
  const handleKeyDown = (event: ReactKeyboardEvent<HTMLButtonElement>) => {
    if (event.key !== 'Enter' && event.key !== ' ') return
    event.preventDefault()
    toggleZoom()
  }
  const handleMouseDown = (event: ReactMouseEvent<HTMLButtonElement>) => {
    if (!isZoomed) return
    event.preventDefault()
    setIsDragging(true)
    dragStart.current = { x: event.clientX, y: event.clientY }
    offsetStart.current = { ...offset }
  }
  const handleMouseMove = (event: ReactMouseEvent<HTMLButtonElement>) => {
    if (!isDragging) return
    setOffset({
      x: offsetStart.current.x + event.clientX - dragStart.current.x,
      y: offsetStart.current.y + event.clientY - dragStart.current.y,
    })
  }
  const stopDragging = () => setIsDragging(false)
  const imageStyle: CSSProperties = {
    transform: `translate(${offset.x}px, ${offset.y}px) scale(${isZoomed ? ZOOM_SCALE : 1})`,
    transition: isDragging ? 'none' : 'transform 200ms ease',
    cursor: isZoomed ? (isDragging ? 'grabbing' : 'grab') : 'zoom-in',
  }

  return { toggleZoom, handleKeyDown, handleMouseDown, handleMouseMove, stopDragging, imageStyle }
}

function useDisplayedMedia(currentMedia: Media | undefined, videoRef: RefObject<HTMLVideoElement>) {
  const videoResumeTimeRef = useRef(0)
  const isVideo = currentMedia?.mediaType === 'video'
  const stream = useMediaStreamURL(isVideo ? currentMedia.id : null, Boolean(isVideo))
  const image = useProgressiveImage({
    assetVersion: currentMedia?.assetVersion,
    mediaId: currentMedia?.id ?? 0,
    variants: {
      thumbnail: currentMedia ? mediaApi.getThumbnailURL(currentMedia.id, 'normal') : null,
      preview: currentMedia && !isVideo ? mediaApi.getPreviewURL(currentMedia.id) : null,
    },
    priority: 1,
    rootMargin: '0px',
  })
  const aspect =
    currentMedia?.width && currentMedia.height && currentMedia.width > 0 && currentMedia.height > 0
      ? currentMedia.width / currentMedia.height
      : undefined
  const previewUrl = image.previewUrl ?? (aspect ? image.thumbnailUrl : undefined)

  const handleVideoError = () => {
    videoResumeTimeRef.current = videoRef.current?.currentTime ?? 0
    stream.retryStreamOnce()
  }
  const restoreVideoTime = () => {
    if (!videoRef.current || videoResumeTimeRef.current <= 0) return
    videoRef.current.currentTime = videoResumeTimeRef.current
    videoResumeTimeRef.current = 0
  }

  return {
    isVideo,
    displayedUrl: isVideo ? stream.streamURL : previewUrl,
    isLoading: isVideo
      ? stream.isStreamLoading
      : !previewUrl && !image.previewFailed && image.state !== 'error',
    aspect,
    previewSettled: Boolean(image.previewUrl || image.previewFailed),
    showingThumbnail: !image.previewUrl,
    poster: image.thumbnailUrl ?? undefined,
    videoRef,
    handleVideoError,
    restoreVideoTime,
  }
}

interface LightboxStageProps {
  startNeighbors?: () => void
  media: Media
  videoRef: RefObject<HTMLVideoElement>
  onVideoPausedChange: (paused: boolean) => void
}

function LightboxStage({
  media,
  videoRef,
  onVideoPausedChange,
  startNeighbors,
}: LightboxStageProps) {
  const displayed = useDisplayedMedia(media, videoRef)
  useEffect(() => {
    if (displayed.previewSettled) startNeighbors?.()
  }, [displayed.previewSettled, startNeighbors])
  const zoom = useImageZoom(media.id)
  const [decoded, setDecoded] = useState<{ url: string; aspect: number }>()
  const aspect = displayed.showingThumbnail
    ? displayed.aspect
    : decoded && decoded.url === displayed.displayedUrl
      ? decoded.aspect
      : undefined
  if (displayed.isLoading) {
    return (
      <Loader2
        aria-label="Loading media"
        className="h-12 w-12 animate-spin text-muted-foreground"
      />
    )
  }
  if (!displayed.displayedUrl)
    return <div className="text-callout text-muted-foreground">Failed to load media</div>
  if (displayed.isVideo) {
    return (
      <video
        ref={displayed.videoRef}
        poster={displayed.poster}
        src={displayed.displayedUrl}
        className="max-h-full max-w-full rounded-sm"
        controls
        loop
        playsInline
        preload="metadata"
        onPlay={() => onVideoPausedChange(false)}
        onPause={() => onVideoPausedChange(true)}
        onError={displayed.handleVideoError}
        onLoadedMetadata={displayed.restoreVideoTime}
      />
    )
  }
  return (
    <button
      type="button"
      className="flex h-full w-full items-center justify-center overflow-hidden"
      style={{ containerType: 'size' }}
      onDoubleClick={zoom.toggleZoom}
      onMouseDown={zoom.handleMouseDown}
      onMouseMove={zoom.handleMouseMove}
      onMouseUp={zoom.stopDragging}
      onMouseLeave={zoom.stopDragging}
      onKeyDown={zoom.handleKeyDown}
      aria-label="Toggle zoom"
    >
      <img
        src={displayed.displayedUrl}
        alt={media.originalFilename}
        className="max-h-full max-w-full select-none object-contain"
        style={{
          ...zoom.imageStyle,
          aspectRatio: aspect,
          width: aspect ? `min(100cqw, ${100 * aspect}cqh)` : '100%',
          height: aspect ? 'auto' : '100%',
          objectFit: displayed.showingThumbnail ? 'cover' : 'contain',
        }}
        onLoad={({ currentTarget }) => {
          const { naturalWidth, naturalHeight } = currentTarget
          if (
            !displayed.showingThumbnail &&
            displayed.displayedUrl &&
            naturalWidth > 0 &&
            naturalHeight > 0
          ) {
            setDecoded({ url: displayed.displayedUrl, aspect: naturalWidth / naturalHeight })
          }
        }}
        draggable={false}
      />
    </button>
  )
}

interface NavigationProps {
  currentIndex: number
  mediaCount: number
  visible: boolean
  onPrevious: () => void
  onNext: () => void
}

function LightboxNavigation({
  currentIndex,
  mediaCount,
  visible,
  onPrevious,
  onNext,
}: NavigationProps) {
  const visibilityClass = visible ? 'opacity-100' : 'pointer-events-none opacity-0'
  return (
    <>
      {currentIndex > 0 && (
        <FloatingButton
          size="regular"
          icon={<ChevronLeft />}
          aria-label="Previous media"
          onClick={onPrevious}
          className={cn(
            'absolute left-[calc(var(--viewer-edge-inset)+env(safe-area-inset-left))] top-1/2 z-viewer-chrome -translate-y-1/2 transition-opacity duration-quick ease-standard motion-reduce:transition-none',
            visibilityClass
          )}
        />
      )}
      {currentIndex < mediaCount - 1 && (
        <FloatingButton
          size="regular"
          icon={<ChevronRight />}
          aria-label="Next media"
          onClick={onNext}
          className={cn(
            'absolute right-[calc(var(--viewer-edge-inset)+env(safe-area-inset-right))] top-1/2 z-viewer-chrome -translate-y-1/2 transition-opacity duration-quick ease-standard motion-reduce:transition-none',
            visibilityClass
          )}
        />
      )}
    </>
  )
}

export default function Lightbox({
  versions,
  mediaIds,
  currentIndex,
  onClose,
  onIndexChange,
  manageHistory,
}: LightboxProps) {
  const handleClose = useLightboxHistory(onClose, manageHistory)
  const videoRef = useRef<HTMLVideoElement>(null)
  const [showDetails, setShowDetails] = useState(true)
  const [isVideoPaused, setIsVideoPaused] = useState(true)
  const mediaState = useLightboxMedia(mediaIds, versions, currentIndex, onIndexChange)
  const isVideo = mediaState.currentMedia?.mediaType === 'video'
  const { chromeVisible, revealChrome, setHasFocusedControl } = useChromeAutoHide(
    isVideo,
    isVideoPaused
  )

  useEffect(() => {
    setIsVideoPaused(true)
  }, [mediaState.currentMedia?.id])

  const goToPrevious = useCallback(() => {
    if (mediaState.safeIndex > 0) onIndexChange(mediaState.safeIndex - 1)
  }, [mediaState.safeIndex, onIndexChange])
  const goToNext = useCallback(() => {
    if (mediaState.safeIndex < mediaIds.length - 1) onIndexChange(mediaState.safeIndex + 1)
  }, [mediaIds.length, mediaState.safeIndex, onIndexChange])

  useEffect(() => {
    const handleKeyDown = (event: globalThis.KeyboardEvent) => {
      revealChrome()
      if (
        event.target instanceof Element &&
        event.target.closest('input, textarea, select, [contenteditable="true"]')
      )
        return
      if (event.altKey || event.ctrlKey || event.metaKey || event.shiftKey) return
      const seekSteps: Record<string, number> = {
        ArrowLeft: -5,
        ArrowRight: 5,
        ArrowUp: 60,
        ArrowDown: -60,
      }
      const seekSeconds = seekSteps[event.key]
      if (mediaState.currentMedia?.mediaType === 'video' && seekSeconds !== undefined) {
        event.preventDefault()
        event.stopPropagation()
        const video = videoRef.current
        if (video && Number.isFinite(video.duration) && video.duration > 0) {
          video.currentTime = Math.max(0, Math.min(video.duration, video.currentTime + seekSeconds))
        }
        return
      }
      if (event.key === 'Escape' || event.key === 'Backspace') {
        event.preventDefault()
        handleClose()
      }
      if (event.key === 'ArrowLeft') goToPrevious()
      if (event.key === 'ArrowRight') goToNext()
    }
    window.addEventListener('keydown', handleKeyDown, true)
    return () => window.removeEventListener('keydown', handleKeyDown, true)
  }, [goToNext, goToPrevious, handleClose, mediaState.currentMedia?.mediaType, revealChrome])

  const { title, subtitle } = viewerTitle(mediaState.currentMedia)
  const chromeVisibilityClass = chromeVisible ? 'opacity-100' : 'pointer-events-none opacity-0'

  const content = (
    <div
      data-media-viewer
      className="absolute inset-0 z-viewer dark flex bg-[hsl(var(--viewer-canvas))] text-foreground [color-scheme:dark]"
      onPointerMove={revealChrome}
      onFocusCapture={(event) => {
        if (
          event.target instanceof Element &&
          event.target.closest('button, a, input, [tabindex]')
        ) {
          setHasFocusedControl(true)
        }
      }}
      onBlurCapture={(event) => {
        const nextTarget = event.relatedTarget
        if (
          !(nextTarget instanceof Element) ||
          !event.currentTarget.contains(nextTarget) ||
          !nextTarget.closest('button, a, input, [tabindex]')
        ) {
          setHasFocusedControl(false)
        }
      }}
    >
      <div className="relative flex min-h-0 min-w-0 flex-1 flex-col">
        <header
          className={cn(
            'pointer-events-none absolute inset-x-0 top-[max(16px,env(safe-area-inset-top))] z-viewer-chrome grid grid-cols-[auto_minmax(0,1fr)_auto] items-center gap-3 pl-[calc(var(--viewer-edge-inset)+env(safe-area-inset-left))] pr-[calc(var(--viewer-edge-inset)+env(safe-area-inset-right))] transition-opacity duration-quick motion-reduce:transition-none',
            chromeVisibilityClass
          )}
        >
          <FloatingButton
            size="regular"
            icon={<ChevronLeft />}
            aria-label="Close viewer"
            onClick={handleClose}
            className={chromeVisible ? 'pointer-events-auto' : ''}
          />
          <FloatingSurface
            size="regular"
            shape="capsule"
            className="flex min-w-0 max-w-full flex-col justify-center justify-self-center px-5 text-center"
          >
            <p className="truncate text-headline">{title}</p>
            {subtitle && (
              <p className="truncate whitespace-pre text-footnote font-normal opacity-[var(--floating-secondary-foreground-alpha)]">
                {subtitle}
              </p>
            )}
          </FloatingSurface>
          <FloatingButton
            size="regular"
            icon={<Info />}
            aria-label="Toggle details"
            aria-pressed={showDetails}
            onClick={() => setShowDetails((current) => !current)}
            className={chromeVisible ? 'pointer-events-auto' : ''}
          />
        </header>
        <div
          className={cn(
            'relative flex min-h-0 min-w-0 flex-1 items-center justify-center',
            isVideo && 'viewer-stage-video'
          )}
        >
          <LightboxNavigation
            currentIndex={mediaState.safeIndex}
            mediaCount={mediaIds.length}
            visible={chromeVisible}
            onPrevious={goToPrevious}
            onNext={goToNext}
          />
          {mediaState.currentMedia ? (
            <LightboxStage
              key={mediaState.currentMedia.id}
              media={mediaState.currentMedia}
              startNeighbors={mediaState.startNeighbors}
              videoRef={videoRef}
              onVideoPausedChange={setIsVideoPaused}
            />
          ) : mediaState.isLoading ? (
            <Loader2 aria-label="Loading media" className="h-12 w-12 animate-spin" />
          ) : (
            <div role="alert" className="flex flex-col items-center gap-3 text-center">
              <p className="text-callout text-foreground">Unable to load media.</p>
              <Button variant="tinted" onClick={mediaState.retry}>
                Retry
              </Button>
            </div>
          )}
        </div>
        <ThumbnailStrip
          versions={mediaState.versions}
          currentVersion={
            mediaState.currentMedia ? (mediaState.currentMedia.assetVersion ?? null) : undefined
          }
          mediaIds={mediaIds}
          currentIndex={mediaState.safeIndex}
          onIndexChange={onIndexChange}
          className={chromeVisibilityClass}
        />
      </div>
      {showDetails && (
        <aside className="hairline-l h-full w-[min(320px,50%)] shrink-0 overflow-y-auto bg-card p-6">
          {mediaState.currentMedia && (
            <>
              <DownloadOriginal key={mediaState.currentMedia.id} media={mediaState.currentMedia} />
              <MediaDetails media={mediaState.currentMedia} className="p-0" />
            </>
          )}
          <div className="hairline-t mt-6 pt-6">
            <p className="text-center text-footnote tabular-nums text-muted-foreground">
              {mediaIds.length ? mediaState.safeIndex + 1 : 0} / {mediaIds.length}
            </p>
          </div>
        </aside>
      )}
    </div>
  )
  const portalTarget = document.getElementById('app-main')
  return portalTarget ? createPortal(content, portalTarget) : content
}
