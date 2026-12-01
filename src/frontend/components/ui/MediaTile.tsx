import {
  useCallback,
  useEffect,
  useRef,
  useState,
  type DragEvent,
  type KeyboardEvent,
  type ReactNode,
} from 'react'
import { useScheduledAsset } from '../../hooks/useScheduledAsset'
import { useProgressiveImage } from '../../hooks/useProgressiveImage'
import { mediaApi } from '../../api/media'
import { trashApi } from '../../api/trash'
import { ImageOff, Play } from 'lucide-react'
import type { Media } from '../../api/types'
import { useMediaStreamURL } from '../../hooks/useMediaStreamURL'
import { mediaFormatBadge } from '../../lib/mediaFormat'
import { cn } from '../../lib/utils'
import SelectionMark from '../media/SelectionMark'

export type MediaTileItem = Pick<
  Media,
  'assetVersion' | 'id' | 'originalFilename' | 'mediaType' | 'mimeType' | 'durationSeconds'
>

export interface MediaTileDragProps {
  draggable: boolean
  isDragged: boolean
  onDragStart: (event: DragEvent<HTMLDivElement>) => void
  onDragOver: (event: DragEvent<HTMLDivElement>) => void
  onDrop: (event: DragEvent<HTMLDivElement>) => void
  onDragEnd: () => void
}

export interface MediaTileProps {
  media: MediaTileItem
  thumbnailUrl: string | null
  selected: boolean | null
  onActivate: (() => void) | null
  onToggleSelect: (() => void) | null
  overlay?: ReactNode | null
  dragProps?: MediaTileDragProps | null
  hoverPreview?: boolean
  activateLabel?: string
  className?: string
}

function formatDuration(seconds: number): string {
  const mins = Math.floor(seconds / 60)
  const secs = Math.floor(seconds % 60)
  return `${mins}:${secs.toString().padStart(2, '0')}`
}

function useHoverPreview(mediaId: number, shouldPreview: boolean, video: boolean) {
  const [isHovering, setIsHovering] = useState(false)
  const [showPreview, setShowPreview] = useState(false)
  const [isVideoPlaying, setIsVideoPlaying] = useState(false)
  const [currentTime, setCurrentTime] = useState(0)
  const videoRef = useRef<HTMLVideoElement>(null)
  const hoverDelayRef = useRef<ReturnType<typeof setTimeout> | null>(null)
  const { streamURL: previewUrl, retryStreamOnce } = useMediaStreamURL(
    shouldPreview && video ? mediaId : null,
    showPreview
  )

  useEffect(() => {
    return () => {
      if (hoverDelayRef.current) clearTimeout(hoverDelayRef.current)
    }
  }, [])

  const handleMouseEnter = useCallback(() => {
    setIsHovering(true)
    if (!shouldPreview) return
    hoverDelayRef.current = setTimeout(() => setShowPreview(true), 500)
  }, [shouldPreview])

  const handleMouseLeave = useCallback(() => {
    setIsHovering(false)
    setShowPreview(false)
    setIsVideoPlaying(false)
    setCurrentTime(0)
    if (hoverDelayRef.current) clearTimeout(hoverDelayRef.current)
    hoverDelayRef.current = null
    if (!videoRef.current) return
    videoRef.current.pause()
    videoRef.current.currentTime = 0
  }, [])

  const handleVideoTimeUpdate = useCallback(() => {
    if (!videoRef.current) return
    setCurrentTime(videoRef.current.currentTime)
    if (videoRef.current.currentTime >= 10) videoRef.current.currentTime = 0
  }, [])

  return {
    isHovering,
    showPreview,
    isVideoPlaying,
    currentTime,
    videoRef,
    previewUrl,
    retryStreamOnce,
    handleMouseEnter,
    handleMouseLeave,
    handleVideoTimeUpdate,
    markVideoPlaying: () => setIsVideoPlaying(true),
  }
}

export default function MediaTile({
  media,
  thumbnailUrl: source,
  selected,
  onActivate,
  onToggleSelect,
  overlay = null,
  dragProps = null,
  hoverPreview = false,
  activateLabel,
  className,
}: MediaTileProps) {
  const [failedUrl, setFailedUrl] = useState<string | null>(null)
  const isVideo = media.mediaType === 'video'
  const image = useProgressiveImage<HTMLDivElement>({
    mediaId: media.id,
    assetVersion: media.assetVersion,
    variants: {
      thumbnail: source,
      preview:
        !isVideo && source
          ? source.includes('/trash/')
            ? trashApi.getTrashPreviewURL(media.id)
            : mediaApi.getPreviewURL(media.id)
          : null,
    },
    priority: 2,
    rootMargin: '0px',
  })
  const thumbnailUrl = image.thumbnailUrl ?? null
  const isGif =
    media.mimeType?.toLowerCase().includes('gif') ||
    media.originalFilename.toLowerCase().endsWith('.gif')
  const shouldPreview = hoverPreview && (isVideo || isGif)
  const preview = useHoverPreview(media.id, shouldPreview, isVideo)
  const previewVisible = preview.isHovering && preview.showPreview && shouldPreview

  const gifPreview = useScheduledAsset(
    previewVisible && isGif && !isVideo ? mediaApi.getPreviewURL(media.id) : null,
    5,
    { mediaId: media.id, assetVersion: media.assetVersion },
    'preview'
  )
  const hoverUrl = isVideo ? preview.previewUrl : gifPreview

  const formatBadge = mediaFormatBadge(media.mimeType, media.originalFilename, media.mediaType)
  const selectionMode = selected !== null
  const isSelected = selected === true
  const dualActionMode = selectionMode && onActivate !== null && onToggleSelect !== null
  const hasError = thumbnailUrl !== null && failedUrl === thumbnailUrl

  const handlePrimaryAction = useCallback(() => {
    if (dualActionMode) {
      onActivate?.()
      return
    }
    if (selectionMode) {
      onToggleSelect?.()
      return
    }
    onActivate?.()
  }, [dualActionMode, onActivate, onToggleSelect, selectionMode])

  const handleKeyDown = useCallback(
    (event: KeyboardEvent<HTMLDivElement>) => {
      if (event.key !== 'Enter' && event.key !== ' ') return
      event.preventDefault()
      handlePrimaryAction()
    },
    [handlePrimaryAction]
  )

  const displayedDuration = previewVisible ? preview.currentTime : (media.durationSeconds ?? 0)

  const tileMediaContent = (
    <>
      {!thumbnailUrl && image.state !== 'error' ? (
        <div className="h-full w-full animate-pulse bg-muted" aria-hidden="true" />
      ) : hasError || image.state === 'error' ? (
        <div className="flex h-full w-full items-center justify-center bg-muted">
          <ImageOff className="h-6 w-6 text-muted-foreground" aria-hidden="true" />
        </div>
      ) : (
        <img
          src={thumbnailUrl ?? undefined}
          alt={media.originalFilename}
          loading="lazy"
          decoding="async"
          onError={() => setFailedUrl(thumbnailUrl)}
          className={cn(
            'pointer-events-none h-full w-full select-none object-cover transition-opacity duration-quick motion-reduce:transition-none',
            preview.isVideoPlaying ? 'opacity-0' : 'opacity-100'
          )}
        />
      )}

      {image.previewUrl && (
        <img
          src={image.previewUrl}
          alt=""
          className="pointer-events-none absolute inset-0 h-full w-full object-cover animate-fade-in motion-reduce:animate-none"
        />
      )}
      {previewVisible && hoverUrl ? (
        isGif ? (
          <img
            src={hoverUrl}
            alt={media.originalFilename}
            className="absolute inset-0 h-full w-full object-cover"
          />
        ) : (
          <video
            ref={preview.videoRef}
            src={hoverUrl}
            className="absolute inset-0 h-full w-full object-cover"
            autoPlay
            muted
            playsInline
            onPlay={preview.markVideoPlaying}
            onTimeUpdate={preview.handleVideoTimeUpdate}
            onError={preview.retryStreamOnce}
          />
        )
      ) : null}

      <div
        className="pointer-events-none absolute inset-0 transition-colors duration-quick group-hover:bg-[hsl(var(--foreground)/var(--glass-pressed-alpha))] motion-reduce:transition-none"
        aria-hidden="true"
      />

      {isVideo && !previewVisible ? (
        <div
          className="scrim-media pointer-events-none absolute left-1/2 top-1/2 -translate-x-1/2 -translate-y-1/2 rounded-full p-2.5 opacity-0 transition-opacity duration-quick group-hover:opacity-100 motion-reduce:transition-none"
          aria-hidden="true"
        >
          <Play className="ml-0.5 h-5 w-5 fill-white" strokeWidth={1.5} />
        </div>
      ) : null}

      {!isVideo && formatBadge ? (
        <span className="scrim-media pointer-events-none absolute right-1.5 top-1.5 rounded-full px-2 py-0.5 text-caption font-semibold">
          {formatBadge}
        </span>
      ) : null}

      {isVideo ? (
        <span className="scrim-media pointer-events-none absolute bottom-1.5 right-1.5 rounded-full px-2 py-0.5 text-caption font-semibold tabular-nums">
          {formatDuration(displayedDuration)}
        </span>
      ) : null}

      {overlay ? (
        <div className="scrim-media pointer-events-none absolute bottom-1.5 left-1.5 max-w-[calc(100%-0.75rem)] truncate rounded-full px-2 py-0.5 text-footnote">
          {overlay}
        </div>
      ) : null}
    </>
  )

  if (dualActionMode) {
    return (
      <div
        ref={image.targetRef}
        data-media-id={media.id}
        className={cn(
          'press group relative aspect-square overflow-hidden rounded-tile bg-muted transition-transform duration-quick ease-standard motion-reduce:transition-none',
          isSelected && 'scale-[0.94] ring-2 ring-inset ring-foreground',
          className
        )}
      >
        <button
          type="button"
          aria-label={activateLabel ?? `Open ${media.originalFilename}`}
          onClick={onActivate ?? undefined}
          onMouseEnter={preview.handleMouseEnter}
          onMouseLeave={preview.handleMouseLeave}
          className="relative block h-full w-full cursor-pointer text-left focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-inset focus-visible:ring-ring"
        >
          {tileMediaContent}
        </button>
        <button
          type="button"
          aria-pressed={isSelected}
          aria-label={`${isSelected ? 'Deselect' : 'Select'} ${media.originalFilename}`}
          onClick={(event) => {
            event.stopPropagation()
            onToggleSelect?.()
          }}
          className="absolute left-1.5 top-1.5 flex h-11 w-11 cursor-pointer items-start justify-start p-0.5 focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-ring"
        >
          <SelectionMark selected={isSelected} />
        </button>
      </div>
    )
  }

  return (
    <div
      ref={image.targetRef}
      data-media-id={media.id}
      role="button"
      tabIndex={0}
      aria-pressed={selectionMode ? isSelected : undefined}
      aria-label={
        selectionMode
          ? `${isSelected ? 'Deselect' : 'Select'} ${media.originalFilename}`
          : (activateLabel ?? `Open ${media.originalFilename}`)
      }
      draggable={dragProps?.draggable}
      onDragStart={dragProps?.onDragStart}
      onDragOver={dragProps?.onDragOver}
      onDrop={dragProps?.onDrop}
      onDragEnd={dragProps?.onDragEnd}
      onClick={handlePrimaryAction}
      onKeyDown={handleKeyDown}
      onMouseEnter={preview.handleMouseEnter}
      onMouseLeave={preview.handleMouseLeave}
      className={cn(
        'press group relative aspect-square cursor-pointer overflow-hidden rounded-tile bg-muted outline-none transition-[transform,opacity] duration-quick ease-standard focus-visible:ring-2 focus-visible:ring-inset focus-visible:ring-ring motion-reduce:transition-none',
        dragProps?.isDragged && 'cursor-move opacity-25 ring-2 ring-ring',
        !dragProps?.isDragged && isSelected && 'scale-[0.94] ring-2 ring-inset ring-foreground',
        className
      )}
    >
      {tileMediaContent}
      {selectionMode ? (
        <span className="pointer-events-none absolute left-2 top-2">
          <SelectionMark selected={isSelected} />
        </span>
      ) : null}
    </div>
  )
}
