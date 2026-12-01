import { useScheduledAsset } from '../../hooks/useScheduledAsset'
import { useEffect, useRef, useState } from 'react'
import { mediaApi } from '../../api/media'
import { cn } from '../../lib/utils'

const GAP = 2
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
  const [regular, setRegular] = useState(
    () => window.matchMedia?.('(min-width: 768px)').matches ?? false
  )
  const thumb = regular ? 30 : 20
  const height = regular ? 44 : 30
  const stride = thumb + GAP
  const extra = height - thumb
  const total = Math.max(0, mediaIds.length * stride + extra - GAP)
  useEffect(() => {
    const query = window.matchMedia?.('(min-width: 768px)')
    if (!query) return
    const update = () => setRegular(query.matches)
    query.addEventListener('change', update)
    return () => query.removeEventListener('change', update)
  }, [])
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
      Math.min(currentIndex * stride - (width - height) / 2, total - width)
    )
    element.scrollLeft = target
    setLeft(target)
  }, [currentIndex, width, stride, height, total])
  const start = Math.max(0, Math.floor((left - extra) / stride) - OVERSCAN)
  const end = Math.min(mediaIds.length, Math.ceil((left + width) / stride) + OVERSCAN)
  return (
    <div
      ref={viewport}
      style={{
        maskImage: `linear-gradient(to right, ${left > 0 ? 'transparent, black 24px' : 'black'}, ${left + width < total ? 'black calc(100% - 24px), transparent' : 'black'})`,
      }}
      role="region"
      aria-label="Media thumbnails"
      className={cn(
        'absolute left-[env(safe-area-inset-left)] right-[env(safe-area-inset-right)] bottom-[max(16px,env(safe-area-inset-bottom))] overflow-x-auto overscroll-x-contain [scrollbar-width:none] transition-opacity duration-quick ease-standard motion-reduce:transition-none',
        className
      )}
      onScroll={(event) => setLeft(event.currentTarget.scrollLeft)}
    >
      <div className="relative mx-auto" style={{ width: total, height }}>
        {mediaIds.slice(start, end).map((id, offset) => {
          const index = start + offset
          return (
            <button
              key={`${index}-${id}`}
              type="button"
              aria-label={`View media ${index + 1}`}
              aria-current={index === currentIndex ? 'true' : undefined}
              onClick={() => onIndexChange(index)}
              className="absolute top-0 cursor-pointer overflow-hidden transition-[left,width] duration-quick ease-standard focus-visible:outline-white motion-reduce:transition-none"
              style={{
                left: index * stride + (index > currentIndex ? extra : 0),
                width: index === currentIndex ? height : thumb,
                height,
                borderRadius: regular ? 4 : 3,
              }}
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
    </div>
  )
}
