import {
  useCallback,
  useEffect,
  useRef,
  useState,
  type CSSProperties,
  type KeyboardEvent as ReactKeyboardEvent,
  type MouseEvent as ReactMouseEvent,
  type RefObject,
} from 'react'
import { createPortal } from 'react-dom'
import { ChevronLeft, ChevronRight, Download, Info, Loader2, X } from 'lucide-react'
import { useLocation } from 'react-router-dom'

import { mediaApi } from '../../api/media'
import type { Media } from '../../api/types'
import { useMediaStreamURL } from '../../hooks/useMediaStreamURL'
import { cn } from '../../lib/utils'
import Button from '../ui/Button'
import GlassSurface from '../ui/GlassSurface'
import { MediaDetails } from './MediaDetails'
import { useProgressiveImage } from '../../hooks/useProgressiveImage'
import { scheduler } from '../../lib/mediaLoading/loadScheduler'
import { loadMediaAsset } from '../../lib/mediaLoading/cache/loadMediaAsset'
import { viewerLoadPlan } from '../../lib/mediaLoading/viewerLoadPlan'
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

function formatViewerDate(dateTaken: string | null): string | null {
  if (!dateTaken) return null
  const date = new Date(dateTaken)
  if (Number.isNaN(date.getTime())) return null
  return date.toLocaleDateString('en-US', {
    year: 'numeric',
    month: 'short',
    day: 'numeric',
  })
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
  currentIndex: number,
  onIndexChange: (index: number) => void
) {
  const safeIndex = Math.max(0, Math.min(currentIndex, mediaIds.length - 1))
  const mediaId = mediaIds[safeIndex]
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
    scheduler.beginGeneration(keep)
    let idleTimer: ReturnType<typeof setTimeout>
    void mediaApi
      .getBatch(ids, controller.signal)
      .then((items) => {
        if (controller.signal.aborted) return
        const media = items.find((item) => item.id === mediaId)
        const ordered = ids.map((id) => items.find((item) => item.id === id))
        const focus = ids.indexOf(mediaId)
        const load = (entry: ReturnType<typeof viewerLoadPlan>[number]) =>
          loadMediaAsset({ ...entry, signal: controller.signal })
            .then((a) => a.release())
            .catch(() => undefined)
        const plan = viewerLoadPlan(ordered, focus, false, metered())
        plan.filter((e) => e.priority === 3).forEach((e) => void load(e))
        const startNeighbors = () => {
          if (controller.signal.aborted || idleTimer !== undefined) return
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
  }, [mediaId, windowKey, retryAttempt])

  useEffect(() => {
    if (mediaIds.length > 0 && currentIndex !== safeIndex) onIndexChange(safeIndex)
  }, [currentIndex, mediaIds.length, safeIndex, onIndexChange])

  const currentResult = result?.id === mediaId ? result : null
  return {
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
        <Button
          variant="glass"
          size="icon"
          aria-label="Previous media"
          onClick={onPrevious}
          className={cn(
            'absolute left-4 top-1/2 z-viewer-chrome -translate-y-1/2 shadow-float transition-opacity duration-quick ease-standard motion-reduce:transition-none',
            visibilityClass
          )}
        >
          <ChevronLeft className="h-5 w-5" aria-hidden="true" />
        </Button>
      )}
      {currentIndex < mediaCount - 1 && (
        <Button
          variant="glass"
          size="icon"
          aria-label="Next media"
          onClick={onNext}
          className={cn(
            'absolute right-4 top-1/2 z-viewer-chrome -translate-y-1/2 shadow-float transition-opacity duration-quick ease-standard motion-reduce:transition-none',
            visibilityClass
          )}
        >
          <ChevronRight className="h-5 w-5" aria-hidden="true" />
        </Button>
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
  const mediaState = useLightboxMedia(mediaIds, currentIndex, onIndexChange)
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

  const viewerDate = formatViewerDate(mediaState.currentMedia?.dateTaken ?? null)
  const chromeVisibilityClass = chromeVisible ? 'opacity-100' : 'pointer-events-none opacity-0'

  const content = (
    <div
      data-media-viewer
      className="absolute inset-0 z-viewer flex bg-background"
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
      <div className="flex min-h-0 min-w-0 flex-1 flex-col">
        <div className="relative flex min-h-0 min-w-0 flex-1 items-center justify-center p-4">
          <GlassSurface
            as="header"
            material="header"
            className={cn(
              'absolute inset-x-0 top-0 z-viewer-chrome flex items-start justify-between gap-4 p-4 pb-8 transition-opacity duration-quick ease-standard motion-reduce:transition-none',
              chromeVisibilityClass
            )}
          >
            <div className="min-w-0">
              {mediaState.currentMedia && (
                <>
                  <p className="truncate text-headline glass-foreground">
                    {viewerDate ?? mediaState.currentMedia.originalFilename}
                  </p>
                  {viewerDate && (
                    <p className="truncate text-footnote glass-secondary">
                      {mediaState.currentMedia.originalFilename}
                    </p>
                  )}
                </>
              )}
            </div>
            <div className="flex shrink-0 items-center gap-2">
              <Button
                variant="glass"
                size="icon"
                aria-label="Toggle details"
                aria-pressed={showDetails}
                onClick={() => setShowDetails((current) => !current)}
                className="shadow-float"
              >
                <Info className="h-5 w-5" aria-hidden="true" />
              </Button>
              <Button
                variant="glass"
                size="icon"
                aria-label="Close viewer"
                onClick={handleClose}
                className="shadow-float"
              >
                <X className="h-5 w-5" aria-hidden="true" />
              </Button>
            </div>
          </GlassSurface>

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
          versions={versions}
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
        <aside className="hairline-l h-full w-[320px] shrink-0 overflow-y-auto bg-card p-6">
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
