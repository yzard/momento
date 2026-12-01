import { useScheduledAsset } from '../../hooks/useScheduledAsset'
import { useEffect, useRef, useState } from 'react'
import { mediaApi } from '../../api/media'
import { cn } from '../../lib/utils'
import GlassSurface from '../ui/GlassSurface'

const ITEM_WIDTH = 60
const OVERSCAN = 2

interface ThumbnailStripProps {
  versions?: readonly (string | null | undefined)[]
  currentVersion: string | null | undefined
  mediaIds: number[]
  currentIndex: number
  onIndexChange: (index: number) => void
  className?: string
}

function StripImage({ id, version }: { id: number; version?: string | null }) {
  const url = useScheduledAsset(
    mediaApi.getThumbnailURL(id, 'tiny'),
    3,
    { mediaId: id, assetVersion: version },
    'tiny'
  )
  return (
    <img
      src={url}
      alt=""

      decoding="async"
      draggable={false}
      className="h-full w-full object-cover"
    />
  )
}

export function ThumbnailStrip({
  mediaIds,
  currentIndex,
  versions,
  currentVersion,
  onIndexChange,
  className,
}: ThumbnailStripProps) {
  const viewport = useRef<HTMLDivElement>(null)
  const [width, setWidth] = useState(0)
  const [left, setLeft] = useState(0)
  useEffect(() => {
    const element = viewport.current
    if (!element) return
    const measure = () => setWidth(element.clientWidth)
    measure()
    const observer = new ResizeObserver(measure)
    observer.observe(element)
    return () => observer.disconnect()
  }, [])
  useEffect(() => {
    const element = viewport.current
    if (!element) return
    const target = Math.max(
      0,
      Math.min(
        currentIndex * ITEM_WIDTH - (width - ITEM_WIDTH) / 2,
        mediaIds.length * ITEM_WIDTH - width
      )
    )
    element.scrollLeft = target
    setLeft(target)
  }, [currentIndex, width, mediaIds.length])
  const start = Math.max(0, Math.floor(left / ITEM_WIDTH) - OVERSCAN)
  const end = Math.min(mediaIds.length, Math.ceil((left + width) / ITEM_WIDTH) + OVERSCAN)
  return (
    <GlassSurface
      ref={viewport}
      material="chrome"
      role="region"
      aria-label="Media thumbnails"
      className={cn(
        'hairline-t shrink-0 overflow-x-auto overscroll-x-contain py-2 transition-opacity duration-quick ease-standard motion-reduce:transition-none',
        className
      )}
      onScroll={(event) => setLeft(event.currentTarget.scrollLeft)}
    >
      <div className="relative h-14" style={{ width: mediaIds.length * ITEM_WIDTH }}>
        {mediaIds.slice(start, end).map((id, offset) => {
          const index = start + offset
          return (
            <button
              key={`${index}-${id}`}
              type="button"
              aria-label={`View media ${index + 1}`}
              aria-current={index === currentIndex ? 'true' : undefined}
              onClick={() => onIndexChange(index)}
              className={`absolute top-0 h-14 w-14 cursor-pointer overflow-hidden rounded-tile border-2 focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-ring ${index === currentIndex ? 'border-foreground' : 'border-transparent opacity-70 hover:opacity-100'}`}
              style={{ left: index * ITEM_WIDTH + 2 }}
            >
              {(index !== currentIndex ||
                currentVersion !== undefined ||
                versions?.[index] !== undefined) && (
                <StripImage
                  id={id}
                  version={
                    index === currentIndex
                      ? (currentVersion ?? versions?.[index])
                      : versions?.[index]
                  }
                />
              )}
            </button>
          )
        })}
      </div>
    </GlassSurface>
  )
}
