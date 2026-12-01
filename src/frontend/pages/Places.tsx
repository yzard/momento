import { useScheduledAsset } from '../hooks/useScheduledAsset'
import { useCollectionScrollAnchor } from '../hooks/useCollectionScrollAnchor'
import { useCallback, useRef, type RefObject } from 'react'
import { useInfiniteQuery } from '@tanstack/react-query'
import { AlertCircle, ChevronLeft, ImageOff, Loader2, MapPinned } from 'lucide-react'
import { useLocation, useNavigate, useParams } from 'react-router-dom'

import { placesApi, type PlaceSummary } from '../api/places'
import type { Media } from '../api/types'
import CollectionOverlay from '../components/common/CollectionOverlay'
import { PageFrame, PageHeader } from '../components/layout/PageLayout'
import PhotoGrid from '../components/timeline/PhotoGrid'
import Button from '../components/ui/Button'
import CollectionCard from '../components/ui/CollectionCard'
import PageState from '../components/ui/PageState'
import ManagedLightbox from '../components/viewer/ManagedLightbox'
import { useCollectionLightbox } from '../hooks/useCollectionLightbox'
import { useInfiniteScroll } from '../hooks/useInfiniteScroll'
import { useEffect, useState } from 'react'
import { queryKeys } from '../lib/queryKeys'

const PAGE_LIMIT = 100

export default function Places() {
  const { placeId } = useParams()
  const navigate = useNavigate()
  const location = useLocation()
  const hasBackground = Boolean(location.state?.collectionBackground)
  const close = useCallback(() => {
    if (hasBackground) navigate(-1)
    else navigate('/places', { replace: true })
  }, [hasBackground, navigate])
  return (
    <div className="relative flex min-h-0 flex-1">
      <div
        className="flex min-h-0 flex-1"
        style={{ visibility: placeId ? 'hidden' : 'visible' }}
        aria-hidden={Boolean(placeId)}
      >
        <PlaceList />
      </div>
      {placeId && (
        <CollectionOverlay close={close}>
          <PlaceDetail placeId={placeId} close={close} />
        </CollectionOverlay>
      )}
    </div>
  )
}

function PlaceList() {
  const active = !useParams().placeId
  const scrollContainerRef = useRef<HTMLDivElement>(null)
  const loadMoreRef = useRef<HTMLDivElement>(null)
  const placesQuery = useInfiniteQuery({
    queryKey: queryKeys.places.all,
    initialPageParam: null as string | null,
    queryFn: ({ pageParam }) => placesApi.list({ cursor: pageParam, limit: PAGE_LIMIT }),
    getNextPageParam: (lastPage) =>
      lastPage.hasMore && lastPage.nextCursor ? lastPage.nextCursor : undefined,
  })
  const places = placesQuery.data?.pages.flatMap((page) => page.places) ?? []

  useCollectionScrollAnchor(scrollContainerRef, placesQuery.dataUpdatedAt)
  useInfiniteScroll({
    scrollContainerRef,
    loadMoreRef,
    hasNextPage: active && placesQuery.hasNextPage,
    isFetchingNextPage: placesQuery.isFetchingNextPage,
    isFetchNextPageError: placesQuery.isFetchNextPageError,
    fetchNextPage: placesQuery.fetchNextPage,
  })

  return (
    <div
      ref={scrollContainerRef}
      className="flex-1 overflow-y-auto scrollbar-thin scrollbar-thumb-muted-foreground/20 scrollbar-track-transparent"
    >
      <PageFrame className="animate-fade-in">
        <PageHeader title="Places" description="Explore your library by city." actions={null} />

        {placesQuery.isLoading ? (
          <PageState
            kind="loading"
            title="Loading places"
            description="Finding locations across your library..."
          />
        ) : null}
        {placesQuery.isError ? (
          <PageState
            kind="error"
            icon={<AlertCircle />}
            title="Unable to load places"
            description="Try the request again."
            action={
              <Button variant="tinted" onClick={() => void placesQuery.refetch()}>
                Try again
              </Button>
            }
          />
        ) : null}
        {!placesQuery.isLoading && !placesQuery.isError && places.length === 0 ? (
          <PageState
            kind="empty"
            icon={<MapPinned />}
            title="No places"
            description="Media with recognized city information will appear here."
          />
        ) : null}

        {places.length > 0 ? (
          <div className="grid grid-cols-1 gap-4 sm:grid-cols-2 lg:grid-cols-3 xl:grid-cols-4 2xl:grid-cols-5">
            {places.map((place) => (
              <PlaceCard key={place.placeId} place={place} />
            ))}
          </div>
        ) : null}

        <PaginationStatus
          loadMoreRef={loadMoreRef}
          isFetching={placesQuery.isFetchingNextPage}
          hasError={placesQuery.isFetchNextPageError}
          retry={() => void placesQuery.fetchNextPage()}
          label="places"
        />
      </PageFrame>
    </div>
  )
}

function PlaceCard({ place }: { place: PlaceSummary }) {
  const cardRef = useRef<HTMLAnchorElement>(null)
  const [path, setPath] = useState<string | null>(null)
  const thumbnailUrl = useScheduledAsset(path, 2, null, null, 'thumbnail')
  useEffect(() => {
    if (!cardRef.current) return
    let active = true
    const observer = new IntersectionObserver(
      (entries) => {
        if (entries.some((e) => e.isIntersecting)) {
          void placesApi.getCover(place.placeId).then((url) => {
            if (active) setPath(url)
          })
        } else setPath(null)
      },
      { rootMargin: '400px' }
    )
    observer.observe(cardRef.current)
    return () => {
      active = false
      observer.disconnect()
    }
  }, [place.placeId])
  const region = [place.state, place.country].filter(Boolean).join(', ')
  const accessibleLocation = [place.city, place.state, place.country].filter(Boolean).join(', ')

  return (
    <CollectionCard
      ref={cardRef}
      collectionKey={place.placeId}
      to={`/places/${encodeURIComponent(place.placeId)}`}
      linkState={{ collectionBackground: true }}
      ariaLabel={`${accessibleLocation}, ${place.mediaCount} media`}
      aspect="landscape"
      title={place.city}
      subtitle={region || null}
      count={place.mediaCount}
      coverUrl={thumbnailUrl ?? null}
      fallbackIcon={<MapPinned className="h-9 w-9 text-muted-foreground/40" aria-hidden="true" />}
      headingLevel="h2"
    />
  )
}

function PlaceDetail({ placeId, close }: { placeId: string; close: () => void }) {
  const scrollContainerRef = useRef<HTMLDivElement>(null)
  const loadMoreRef = useRef<HTMLDivElement>(null)
  const lightbox = useCollectionLightbox()
  const placeQuery = useInfiniteQuery({
    queryKey: queryKeys.places.detail(placeId),
    initialPageParam: null as string | null,
    queryFn: ({ pageParam }) => placesApi.get({ placeId, cursor: pageParam, limit: PAGE_LIMIT }),
    getNextPageParam: (lastPage) =>
      lastPage.hasMore && lastPage.nextCursor ? lastPage.nextCursor : undefined,
  })
  const place = placeQuery.data?.pages[0]?.place
  const media = placeQuery.data?.pages.flatMap((page) => page.media) ?? []
  const mediaIds = media.map((placeMedia) => placeMedia.id)

  useInfiniteScroll({
    scrollContainerRef,
    loadMoreRef,
    hasNextPage: placeQuery.hasNextPage,
    isFetchingNextPage: placeQuery.isFetchingNextPage,
    isFetchNextPageError: placeQuery.isFetchNextPageError,
    fetchNextPage: placeQuery.fetchNextPage,
  })

  const openMedia = (selectedMedia: Media) => {
    lightbox.open(
      selectedMedia.id,
      mediaIds,
      media.map((item) => item.assetVersion)
    )
  }

  const backLink = (
    <Button variant="plain" icon={<ChevronLeft className="h-4 w-4" />} onClick={close}>
      All places
    </Button>
  )

  return (
    <div
      ref={scrollContainerRef}
      className="flex-1 overflow-y-auto scrollbar-thin scrollbar-thumb-muted-foreground/20 scrollbar-track-transparent"
    >
      <PageFrame className="animate-fade-in">
        {place ? (
          <PageHeader
            title={`${place.city}, ${place.country}`}
            description={`${place.mediaCount} media in this place.`}
            actions={backLink}
          />
        ) : (
          <div className="pt-16 md:pt-6">{backLink}</div>
        )}

        {placeQuery.isLoading ? (
          <PageState
            kind="loading"
            title="Loading place"
            description="Retrieving associated media..."
          />
        ) : null}
        {placeQuery.isError ? (
          <PageState
            kind="error"
            icon={<AlertCircle />}
            title="Unable to load place"
            description="Try the request again."
            action={
              <Button variant="tinted" onClick={() => void placeQuery.refetch()}>
                Try again
              </Button>
            }
          />
        ) : null}

        {place ? (
          <>
            {media.length > 0 ? (
              <PhotoGrid media={media} onPhotoClick={openMedia} selection={null} />
            ) : (
              <PageState
                kind="empty"
                icon={<ImageOff />}
                title="No associated media"
                description="This place has no accessible media."
              />
            )}
          </>
        ) : null}

        <PaginationStatus
          loadMoreRef={loadMoreRef}
          isFetching={placeQuery.isFetchingNextPage}
          hasError={placeQuery.isFetchNextPageError}
          retry={() => void placeQuery.fetchNextPage()}
          label="media"
        />
      </PageFrame>

      <ManagedLightbox controller={lightbox} />
    </div>
  )
}

function PaginationStatus({
  loadMoreRef,
  isFetching,
  hasError,
  retry,
  label,
}: {
  loadMoreRef: RefObject<HTMLDivElement>
  isFetching: boolean
  hasError: boolean
  retry: () => void
  label: string
}) {
  return (
    <div ref={loadMoreRef} className="flex min-h-16 items-center justify-center" aria-live="polite">
      {isFetching ? (
        <span className="flex items-center gap-2 text-footnote text-muted-foreground">
          <Loader2 className="h-4 w-4 animate-spin text-muted-foreground" />
          Loading more {label}...
        </span>
      ) : null}
      {hasError ? (
        <Button variant="tinted" onClick={retry}>
          Retry loading {label}
        </Button>
      ) : null}
    </div>
  )
}
