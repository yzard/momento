import { forwardRef, type ReactNode } from 'react'
import { Link } from 'react-router-dom'
import { Folder } from 'lucide-react'
import { cn } from '../../lib/utils'
import { useProgressiveImage } from '../../hooks/useProgressiveImage'
import SelectionMark from '../media/SelectionMark'

export type CollectionCardAspect = 'square' | 'landscape'

export interface CollectionCardProps {
  title: string | null
  subtitle: string | null
  count: number | null
  countText?: string | null
  coverImage?: ReactNode
  coverUrl: string | null
  coverRefs?: Array<{ mediaId: number; assetVersion?: string | null }>
  coverUrls?: Array<string | null>
  coverFailed?: boolean
  retryOverlay?: ReactNode | null
  fallbackIcon?: ReactNode
  aspect: CollectionCardAspect
  onActivate?: () => void
  to?: string
  linkState?: unknown
  ariaLabel?: string
  collectionKey?: string | number
  headingLevel?: 'h2' | 'h3'
  trailingAction?: ReactNode | null
  selected?: boolean | null
  onToggleSelect?: () => void
  selectLabel?: string
  className?: string
}

function CoverThumbnail({
  path,
  mediaRef,
}: {
  path: string
  mediaRef?: { mediaId: number; assetVersion?: string | null }
}) {
  const image = useProgressiveImage<HTMLImageElement>({
    mediaId: mediaRef?.mediaId ?? path,
    assetVersion: mediaRef?.assetVersion,
    variants: { thumbnail: path, preview: null },
    priority: 2,
    rootMargin: '0px',
  })
  return (
    <img
      ref={image.targetRef}
      src={image.thumbnailUrl ?? undefined}
      alt=""
      decoding="async"
      className="h-full w-full object-cover"
    />
  )
}

function collageGridClass(thumbnailCount: number): string {
  if (thumbnailCount === 1) return 'grid-cols-1 grid-rows-1'
  return 'grid-cols-2 grid-rows-2'
}

function collageCellClass(index: number, thumbnailCount: number): string {
  if (thumbnailCount === 2) return 'row-span-2'
  if (thumbnailCount === 3 && index === 0) return 'row-span-2'
  return ''
}

const ASPECT_CLASS: Record<CollectionCardAspect, string> = {
  square: 'aspect-square',
  landscape: 'aspect-[3/2]',
}

const CollectionCard = forwardRef<HTMLElement, CollectionCardProps>(function CollectionCard(
  {
    title,
    subtitle,
    count,
    countText = null,
    coverUrl,
    coverImage,
    coverUrls,
    coverRefs,
    coverFailed = false,
    retryOverlay = null,
    fallbackIcon,
    aspect,
    onActivate,
    to,
    linkState,
    ariaLabel,
    collectionKey,
    headingLevel = 'h3',
    trailingAction = null,
    selected = null,
    onToggleSelect,
    selectLabel,
    className,
  },
  ref
) {
  const Heading = headingLevel
  const hasCollage = Array.isArray(coverUrls) && coverUrls.length > 0
  const hasCover = hasCollage || (Boolean(coverUrl || coverImage) && !coverFailed)
  const displayedCount = countText ?? (count !== null ? String(count) : null)
  const hasFooterText = Boolean(title || subtitle || displayedCount)
  const isSelected = selected === true

  const mediaElement =
    coverImage ??
    (hasCollage ? (
      <div
        className={cn('grid h-full w-full gap-px bg-black/20', collageGridClass(coverUrls.length))}
      >
        {coverUrls.map((url, index) => (
          <div
            key={`${index}-${url ?? 'empty'}`}
            className={cn(
              'min-h-0 min-w-0 overflow-hidden bg-muted',
              collageCellClass(index, coverUrls.length)
            )}
          >
            {url ? <CoverThumbnail path={url} mediaRef={coverRefs?.[index]} /> : null}
          </div>
        ))}
      </div>
    ) : coverUrl ? (
      <img
        src={coverUrl}
        alt=""
        loading="lazy"
        decoding="async"
        className={cn('h-full w-full object-cover', coverFailed && 'invisible')}
      />
    ) : (
      <div className="flex h-full w-full items-center justify-center bg-muted">
        {fallbackIcon ?? (
          <Folder
            className="h-10 w-10 text-muted-foreground/50"
            aria-hidden="true"
            strokeWidth={1.25}
          />
        )}
      </div>
    ))

  const overlayElement = hasFooterText ? (
    hasCover ? (
      <div className="pointer-events-none absolute inset-x-0 bottom-0 flex h-[45%] min-h-[56px] items-end bg-gradient-to-t from-black/60 to-transparent px-3.5 pb-3 text-white">
        <div className="flex w-full items-end justify-between gap-2">
          <div className="min-w-0">
            {title ? (
              <Heading className="truncate text-headline text-white">{title}</Heading>
            ) : null}
            {subtitle ? (
              <p className="mt-0.5 truncate text-footnote text-white/85">{subtitle}</p>
            ) : null}
          </div>
          {displayedCount ? (
            <span className="scrim-media shrink-0 rounded-full px-2 py-0.5 text-caption font-semibold tabular-nums">
              {displayedCount}
            </span>
          ) : null}
        </div>
      </div>
    ) : (
      <div className="pointer-events-none absolute inset-x-0 bottom-0 flex items-end justify-between gap-2 px-3.5 pb-3 text-foreground">
        <div className="min-w-0">
          {title ? (
            <Heading className="truncate text-headline text-foreground">{title}</Heading>
          ) : null}
          {subtitle ? (
            <p className="mt-0.5 truncate text-footnote text-muted-foreground">{subtitle}</p>
          ) : null}
        </div>
        {displayedCount ? (
          <span className="shrink-0 text-caption font-semibold tabular-nums text-muted-foreground">
            {displayedCount}
          </span>
        ) : null}
      </div>
    )
  ) : null

  const needsWrapper = Boolean(trailingAction || selected !== null || retryOverlay || coverImage)

  const cardSurfaceClasses = cn(
    'press relative block w-full overflow-hidden rounded-md bg-muted text-left hairline transition-[transform,opacity] duration-quick ease-standard focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-inset focus-visible:ring-ring motion-reduce:transition-none',
    !needsWrapper && 'group',
    ASPECT_CLASS[aspect],
    isSelected && 'ring-2 ring-inset ring-foreground',
    !needsWrapper && className
  )

  const hoverLayer = (
    <div
      className="pointer-events-none absolute inset-0 transition-colors duration-quick group-hover:bg-[hsl(var(--foreground)/var(--glass-pressed-alpha))] motion-reduce:transition-none"
      aria-hidden="true"
    />
  )

  const interactiveCard = to ? (
    <Link
      ref={ref as never}
      to={to}
      state={linkState}
      data-collection-key={collectionKey}
      aria-label={ariaLabel}
      className={cardSurfaceClasses}
    >
      {mediaElement}
      {hoverLayer}
      {overlayElement}
    </Link>
  ) : (
    <button
      ref={ref as never}
      type="button"
      data-collection-key={collectionKey}
      aria-label={ariaLabel}
      onClick={onActivate}
      className={cn(cardSurfaceClasses, 'cursor-pointer')}
    >
      {mediaElement}
      {hoverLayer}
      {overlayElement}
    </button>
  )

  if (!needsWrapper) {
    return interactiveCard
  }

  return (
    <div className={cn('group relative', className)} data-collection-key={collectionKey}>
      {interactiveCard}
      {retryOverlay}
      {selected !== null && onToggleSelect ? (
        <button
          type="button"
          aria-label={selectLabel ?? `${isSelected ? 'Deselect' : 'Select'} ${title ?? 'item'}`}
          aria-pressed={isSelected}
          onClick={(event) => {
            event.stopPropagation()
            onToggleSelect()
          }}
          className="absolute left-2 top-2 flex h-11 w-11 cursor-pointer items-start justify-start focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-ring"
        >
          <SelectionMark selected={isSelected} />
        </button>
      ) : null}
      {trailingAction ? (
        <div className="absolute right-2 top-2 z-sticky transition-opacity duration-quick [@media(hover:hover)]:opacity-0 [@media(hover:hover)]:group-hover:opacity-100 [@media(hover:hover)]:focus-within:opacity-100">
          {trailingAction}
        </div>
      ) : null}
    </div>
  )
})

export default CollectionCard
