import {
  useCallback,
  useEffect,
  useLayoutEffect,
  useRef,
  useState,
  type CSSProperties,
  type ReactNode,
} from 'react'
import { AlertCircle, Image as ImageIcon, Loader2 } from 'lucide-react'
import type {
  GroupBy,
  MediaTypeFilter,
  TimelineClassification,
  TimelineMarker,
} from '../../api/media'
import type { Media } from '../../api/types'
import { useActiveTimelineMarker, useTimelinePaging } from '../../hooks/useTimelineNavigation'
import { useTimelineMarkers, useTimelineWindow } from '../../hooks/useTimeline'
import { timelinePresentation } from '../../lib/timelinePresentation'
import { PageFrame } from '../layout/PageLayout'
import { FloatingStatus } from '../ui/FloatingGlass'
import PageState from '../ui/PageState'
import DateHeader from './DateHeader'
import PhotoGrid, { type PhotoGridSelection } from './PhotoGrid'
import TimelineDateCapsule from './TimelineDateCapsule'
import TimelineScrubber from './TimelineScrubber'

const EMPTY_MARKERS: TimelineMarker[] = []

interface TimelineViewProps {
  header: ReactNode
  message: ReactNode
  onPhotoClick: (media: Media, allMedia: Media[]) => void
  selection: PhotoGridSelection | null
  groupBy: GroupBy
  search: string
  mediaType: MediaTypeFilter | null
  classification: TimelineClassification | null
}

function TimelineEmptyState({
  classification,
  mediaType,
  search,
}: Pick<TimelineViewProps, 'classification' | 'mediaType' | 'search'>) {
  const { mediaLabel, emptyDescription } = timelinePresentation(mediaType, classification)
  return (
    <PageState
      kind="empty"
      icon={<ImageIcon />}
      title={search ? `No matching ${mediaLabel}` : `No ${mediaLabel} yet`}
      description={search ? `No ${mediaLabel} matched "${search}".` : emptyDescription}
    />
  )
}

function timelineStatus(isLoading: boolean, error: unknown) {
  if (isLoading) {
    return (
      <PageState
        kind="loading"
        title="Loading your memories"
        description="Loading your memories..."
      />
    )
  }
  if (error) {
    return (
      <PageState
        kind="error"
        icon={<AlertCircle />}
        title="Unable to load photos"
        description="Please try again later"
      />
    )
  }
  return null
}

function TimelineActivityIndicators({
  isFetching,
  isLoadingNewer,
}: {
  isFetching: boolean
  isLoadingNewer: boolean
}) {
  return (
    <>
      {isFetching && (
        <FloatingStatus className="absolute right-4 top-2 z-chrome">
          <Loader2 className="h-3.5 w-3.5 animate-spin" aria-hidden="true" /> Updating timeline
        </FloatingStatus>
      )}
      {isLoadingNewer && (
        <div className="pointer-events-none absolute left-1/2 top-4 z-chrome -translate-x-1/2">
          <Loader2 className="h-5 w-5 animate-spin text-muted-foreground" />
        </div>
      )}
    </>
  )
}

export default function TimelineView({
  header,
  message,
  onPhotoClick,
  selection,
  groupBy,
  search,
  mediaType,
  classification,
}: TimelineViewProps) {
  const scrollRef = useRef<HTMLDivElement>(null)
  const headerRef = useRef<HTMLDivElement>(null)
  const [headerHeight, setHeaderHeight] = useState(0)
  useLayoutEffect(() => {
    const element = headerRef.current
    if (!element) return
    const measure = () => setHeaderHeight(element.offsetHeight)
    measure()
    if (typeof ResizeObserver === 'undefined') return
    const observer = new ResizeObserver(measure)
    observer.observe(element)
    return () => observer.disconnect()
  }, [])
  const [jump, setJump] = useState<{ marker: TimelineMarker; revision: number } | null>(null)
  const markerQuery = useTimelineMarkers(mediaType, classification, search)
  const { data: markerData, isLoading: isLoadingMarkers, error: markerError } = markerQuery
  const markers = markerData?.markers ?? EMPTY_MARKERS

  // A fresh marker response must start at the latest page even when the marker list is unchanged.
  const selectedMarker =
    jump && jump.revision === markerQuery.dataUpdatedAt ? jump.marker : (markers[0] ?? null)

  const timeline = useTimelineWindow({
    groupBy,
    search,
    mediaType,
    classification,
    marker: selectedMarker,
    refreshKey: markerQuery.dataUpdatedAt,
  })

  const {
    groups: timelineGroups,
    hasNextPage,
    hasPreviousPage,
    isFetching,
    isLoadingOlder,
    isLoadingNewer,
    isLoading,
    error,
    loadOlder: requestOlder,
    loadNewer: requestNewer,
  } = timeline

  const { pinnedGroupDate, activeMarkerIndex, setActiveMarkerIndex, updateActiveMarker } =
    useActiveTimelineMarker(scrollRef, markers, timelineGroups, headerHeight)
  const paging = useTimelinePaging({
    scrollRef,
    contentKey: timelineGroups.flatMap((group) => group.media.map((media) => media.id)).join(','),
    hasOlder: hasNextPage,
    hasNewer: hasPreviousPage,
    isLoadingOlder,
    isLoadingNewer,
    requestOlder,
    requestNewer,
    updateActiveMarker,
  })
  const { handleScroll, handleWheel, reset: resetPaging } = paging

  useEffect(() => {
    setJump(null)
    setActiveMarkerIndex(0)
    resetPaging()
  }, [groupBy, markerData, markerQuery.dataUpdatedAt, resetPaging, setActiveMarkerIndex])

  const handleMarkerSelect = useCallback(
    (marker: TimelineMarker) => {
      const markerIndex = markers.findIndex((item) => item.label === marker.label)
      setJump({ marker, revision: markerQuery.dataUpdatedAt })
      if (markerIndex >= 0) setActiveMarkerIndex(markerIndex)
      resetPaging()
    },
    [markers, markerQuery.dataUpdatedAt, resetPaging, setActiveMarkerIndex]
  )

  const status = timelineStatus(
    isLoadingMarkers || (selectedMarker !== null && isLoading),
    markerError || error
  )

  const allMedia = timelineGroups.flatMap((group) => group.media)

  return (
    <div
      className="relative min-h-0 flex-1"
      data-timeline-paging={
        hasPreviousPage || isLoadingNewer || isLoading || isLoadingMarkers ? '' : undefined
      }
      style={{ '--timeline-header-height': `${headerHeight}px` } as CSSProperties}
    >
      <div
        ref={scrollRef}
        style={{ overflowAnchor: 'none' }}
        className="h-full overflow-y-auto overscroll-contain"
        onScroll={handleScroll}
        onWheel={handleWheel}
      >
        <PageFrame className={selection ? 'pb-24' : 'pb-0'}>
          <div ref={headerRef} className="sticky top-0 z-chrome">
            {header}
          </div>
          {message}
          {status ??
            (markers.length === 0 ? (
              <TimelineEmptyState
                classification={classification}
                mediaType={mediaType}
                search={search}
              />
            ) : (
              <div className="pr-4 md:pr-20">
                {timelineGroups.map((group) => (
                  <section key={group.date} data-timeline-group={group.date} className="mb-2">
                    <DateHeader date={group.date} count={group.media.length} groupBy={groupBy} />
                    <PhotoGrid
                      media={group.media}
                      onPhotoClick={(media) => onPhotoClick(media, allMedia)}
                      selection={selection}
                    />
                  </section>
                ))}
                {isLoadingOlder && (
                  <div className="flex justify-center py-8">
                    <Loader2 className="h-6 w-6 animate-spin text-muted-foreground" />
                  </div>
                )}
                {!hasNextPage && (
                  <div className="py-10 text-center text-footnote text-muted-foreground">
                    End of timeline
                  </div>
                )}
              </div>
            ))}
        </PageFrame>
      </div>
      {markers.length > 0 && !status && (
        <div className="pointer-events-none absolute inset-x-0 bottom-0 top-[var(--timeline-header-height)] z-chrome [&>aside]:pointer-events-auto">
          <TimelineDateCapsule date={pinnedGroupDate} groupBy={groupBy} isFetching={isFetching} />
          <TimelineActivityIndicators isFetching={isFetching} isLoadingNewer={isLoadingNewer} />
          <TimelineScrubber
            markers={markers}
            activeMarkerIndex={activeMarkerIndex}
            onMarkerSelect={handleMarkerSelect}
            onWheel={handleWheel}
          />
        </div>
      )}
    </div>
  )
}
