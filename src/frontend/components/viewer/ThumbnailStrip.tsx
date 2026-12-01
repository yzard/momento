import { useScheduledAsset } from '../../hooks/useScheduledAsset'
import { useEffect, useLayoutEffect, useRef, useState } from 'react'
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

function StripImage({
  id,
  version,
  allowLoad,
}: {
  id: number
  version?: string | null
  allowLoad: boolean
}) {
  const url = useScheduledAsset(
    mediaApi.getThumbnailURL(id, 'tiny'),
    3,
    { mediaId: id, assetVersion: version },
    'tiny',
    0,
    undefined,
    allowLoad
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
  const content = useRef<HTMLDivElement>(null)
  const previousIndex = useRef(currentIndex)
  const [glideFrom, setGlideFrom] = useState<number | null>(null)
  const [width, setWidth] = useState(0)
  const [regular, setRegular] = useState(
    () => window.matchMedia?.('(min-width: 768px)').matches ?? false
  )
  const thumb = regular ? 30 : 20
  const height = regular ? 44 : 30
  const stride = thumb + GAP
  const [left, setLeft] = useState(() => currentIndex * stride)
  const extra = height - thumb
  const total = Math.max(0, mediaIds.length * stride + extra - GAP)
  useEffect(() => {
    const query = window.matchMedia?.('(min-width: 768px)')
    if (!query) return
    const update = () => setRegular(query.matches)
    query.addEventListener('change', update)
    return () => query.removeEventListener('change', update)
  }, [])
  useLayoutEffect(() => {
    const element = viewport.current
    if (!element) return
    const measure = () => setWidth(element.clientWidth)
    measure()
    const observer = new ResizeObserver(measure)
    observer.observe(element)
    return () => observer.disconnect()
  }, [])
  useLayoutEffect(() => {
    const element = viewport.current
    if (!element) return
    const target = Math.max(
      0,
      Math.min(currentIndex * stride - (width - height) / 2, total - width)
    )
    const inner = content.current
    if (!inner || !width) return
    const matrix = getComputedStyle(inner).transform
    const translation =
      matrix && matrix !== 'none' && typeof DOMMatrixReadOnly !== 'undefined'
        ? new DOMMatrixReadOnly(matrix).m41
        : 0
    const previous = element.scrollLeft - translation
    const delta = target - previous
    const glide =
      previousIndex.current !== currentIndex &&
      delta !== 0 &&
      Math.abs(delta) <= width &&
      !window.matchMedia?.('(prefers-reduced-motion: reduce)').matches
    previousIndex.current = currentIndex
    inner.style.transition = 'none'
    inner.style.transform = glide ? 'translateX(' + delta + 'px)' : 'none'
    element.scrollLeft = target
    if (glide) {
      void inner.offsetWidth
      inner.style.transition = 'transform var(--motion-quick) var(--ease-standard)'
      inner.style.transform = 'none'
    }
    setGlideFrom(glide ? previous : null)
    setLeft(target)
  }, [currentIndex, width, stride, height, total])
  const stopGlide = () => {
    if (content.current && glideFrom !== null) {
      const matrix = getComputedStyle(content.current).transform
      const translation = matrix === 'none' ? 0 : new DOMMatrixReadOnly(matrix).m41
      content.current.style.transition = 'none'
      content.current.style.transform = 'none'
      if (viewport.current) viewport.current.scrollLeft -= translation
      setGlideFrom(null)
    }
  }
  const start = Math.max(
    0,
    Math.floor((Math.min(left, glideFrom ?? left) - extra) / stride) - OVERSCAN
  )
  const end = Math.min(
    mediaIds.length,
    Math.ceil((Math.max(left, glideFrom ?? left) + width) / stride) + OVERSCAN
  )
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
      onPointerDown={stopGlide}
      onWheel={stopGlide}
      onTouchStart={stopGlide}
      onScroll={(event) => setLeft(event.currentTarget.scrollLeft)}
    >
      <div
        ref={content}
        onTransitionEnd={(e) => {
          if (e.target === e.currentTarget) setGlideFrom(null)
        }}
        className="relative mx-auto"
        style={{ width: total, height }}
      >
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
              <StripImage
                allowLoad={
                  index !== currentIndex ||
                  currentVersion !== undefined ||
                  versions?.[index] !== undefined
                }
                id={id}
                version={
                  index === currentIndex ? (currentVersion ?? versions?.[index]) : versions?.[index]
                }
              />
            </button>
          )
        })}
      </div>
    </div>
  )
}
