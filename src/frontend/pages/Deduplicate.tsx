import { useRef, useState, type RefObject } from 'react'
import { useInfiniteQuery, useMutation, useQueryClient } from '@tanstack/react-query'
import { AlertCircle, ImageOff, Loader2, Trash2 } from 'lucide-react'
import { duplicatesApi, type DuplicateGroup } from '../api/duplicates'
import { mediaApi } from '../api/media'
import type { Media } from '../api/types'
import ConfirmationDialog from '../components/common/ConfirmationDialog'
import { PageFrame, PageHeader } from '../components/layout/PageLayout'
import Button from '../components/ui/Button'
import MediaTile from '../components/ui/MediaTile'
import PageState from '../components/ui/PageState'
import SelectionBar from '../components/ui/SelectionBar'
import ManagedLightbox from '../components/viewer/ManagedLightbox'
import { useAuth } from '../hooks/useAuth'
import { useInfiniteScroll } from '../hooks/useInfiniteScroll'
import { useLightbox } from '../hooks/useLightbox'
import { invalidateMediaConsumers, queryKeys } from '../lib/queryKeys'

const GROUP_PAGE_SIZE = 20
const originalFilenameCollator = new Intl.Collator(undefined, {
  numeric: true,
  sensitivity: 'base',
})

function formatFileSize(fileSize: number | null): string {
  if (fileSize === null) return 'Unknown size'
  if (fileSize < 1024) return `${fileSize} B`
  if (fileSize < 1024 * 1024) return `${Math.round(fileSize / 1024)} KB`
  return `${(fileSize / (1024 * 1024)).toFixed(1)} MB`
}

function formatDimensions(media: Media): string {
  if (media.width === null || media.height === null) return 'Unknown dimensions'
  return `${media.width} x ${media.height}`
}

function sortByOriginalFilename(mediaItems: Media[]): Media[] {
  return [...mediaItems].sort(
    (left, right) =>
      originalFilenameCollator.compare(left.originalFilename, right.originalFilename) ||
      left.id - right.id
  )
}

function toggleMediaId(currentIds: Set<number>, mediaId: number): Set<number> {
  const nextIds = new Set(currentIds)
  if (nextIds.has(mediaId)) nextIds.delete(mediaId)
  else nextIds.add(mediaId)
  return nextIds
}

interface DuplicateGroupsContentProps {
  groups: DuplicateGroup[]
  isLoading: boolean
  isError: boolean
  hasNextPage: boolean
  isFetchNextPageError: boolean
  isFetchingNextPage: boolean
  loadMoreRef: RefObject<HTMLDivElement>
  selectedIds: Set<number>
  onRetry: () => void
  onLoadMore: () => void
  onToggle: (mediaId: number) => void
  onInspect: (media: Media, groupItems: Media[]) => void
}

function DuplicateGroupsContent(props: DuplicateGroupsContentProps) {
  if (props.isLoading) {
    return (
      <PageState
        kind="loading"
        title="Loading duplicate groups"
        description="Checking your accessible media..."
      />
    )
  }
  if (props.isError) {
    return (
      <PageState
        kind="error"
        icon={<AlertCircle />}
        title="Unable to load duplicate groups"
        description="Try the request again. Existing media has not been changed."
        action={
          <Button variant="tinted" onClick={props.onRetry}>
            Try again
          </Button>
        }
      />
    )
  }
  if (props.groups.length === 0) {
    return (
      <PageState
        kind="empty"
        icon={<ImageOff />}
        title="No duplicate groups"
        description="No similar media is currently available in your library."
      />
    )
  }

  return (
    <div className="space-y-8">
      {props.groups.map((group) => (
        <DuplicateGroupSection
          key={group.clusterId}
          group={group}
          selectedIds={props.selectedIds}
          onToggle={props.onToggle}
          onInspect={props.onInspect}
        />
      ))}
      {(props.hasNextPage || props.isFetchNextPageError) && (
        <div
          ref={props.loadMoreRef}
          className="flex min-h-11 justify-center pt-2"
          role="status"
          aria-live="polite"
        >
          {props.isFetchNextPageError ? (
            <Button variant="tinted" onClick={props.onLoadMore}>
              Retry loading groups
            </Button>
          ) : props.isFetchingNextPage ? (
            <span className="flex items-center gap-2 text-footnote text-muted-foreground">
              <Loader2 className="h-4 w-4 animate-spin" />
              Loading more groups...
            </span>
          ) : (
            <span className="sr-only">More groups load automatically while scrolling</span>
          )}
        </div>
      )}
    </div>
  )
}

function DeduplicateTotals({
  totalGroups,
  totalMedia,
}: {
  totalGroups: number
  totalMedia: number
}) {
  return (
    <div
      className="mb-8 flex flex-wrap items-center gap-4 text-footnote tabular-nums text-muted-foreground"
      aria-label="Deduplicate totals"
    >
      <span>Total {totalGroups} Similar Groups</span>
      <span aria-hidden="true">·</span>
      <span>Total {totalMedia} Media</span>
    </div>
  )
}

export default function Deduplicate() {
  const { user } = useAuth()
  const queryClient = useQueryClient()
  const [selectedIds, setSelectedIds] = useState<Set<number>>(new Set())
  const [showTrashConfirmation, setShowTrashConfirmation] = useState(false)
  const lightbox = useLightbox()
  const scrollContainerRef = useRef<HTMLDivElement>(null)
  const loadMoreRef = useRef<HTMLDivElement>(null)

  const groupsQuery = useInfiniteQuery({
    queryKey: queryKeys.duplicates.list(user?.id),
    queryFn: ({ pageParam }) => duplicatesApi.list({ cursor: pageParam, limit: GROUP_PAGE_SIZE }),
    initialPageParam: null as string | null,
    getNextPageParam: (lastPage) =>
      lastPage.hasMore && lastPage.nextCursor ? lastPage.nextCursor : undefined,
  })
  const { fetchNextPage, hasNextPage, isFetchNextPageError, isFetchingNextPage } = groupsQuery

  useInfiniteScroll({
    scrollContainerRef,
    loadMoreRef,
    hasNextPage,
    isFetchingNextPage,
    isFetchNextPageError,
    fetchNextPage,
  })

  const trashMutation = useMutation({
    mutationFn: (mediaIds: number[]) => mediaApi.delete(mediaIds),
    onSuccess: () => {
      setSelectedIds(new Set())
      setShowTrashConfirmation(false)
      void invalidateMediaConsumers(queryClient)
    },
    onError: () => setShowTrashConfirmation(false),
  })

  const groups = groupsQuery.data?.pages.flatMap((page) => page.groups) ?? []
  const totals = groupsQuery.data?.pages[0]

  const toggleSelection = (mediaId: number) => {
    setSelectedIds((currentIds) => toggleMediaId(currentIds, mediaId))
  }

  const handleMoveToTrash = () => {
    if (selectedIds.size === 0) return
    trashMutation.mutate(Array.from(selectedIds))
  }

  const handleInspect = (media: Media, groupItems: Media[]) => {
    lightbox.open(
      media.id,
      groupItems.map((item) => item.id),
      groupItems.map((item) => item.assetVersion)
    )
  }

  return (
    <div
      ref={scrollContainerRef}
      className="flex-1 overflow-y-auto scrollbar-thin scrollbar-thumb-muted-foreground/20 scrollbar-track-transparent"
    >
      <PageFrame className={selectedIds.size > 0 ? 'animate-fade-in pb-28' : 'animate-fade-in'}>
        <PageHeader
          title="Deduplicate"
          description="Review similar media and keep the versions you want."
          actions={null}
        />
        {!groupsQuery.isLoading && !groupsQuery.isError && totals && (
          <DeduplicateTotals totalGroups={totals.totalGroups} totalMedia={totals.totalMedia} />
        )}

        <DuplicateGroupsContent
          groups={groups}
          isLoading={groupsQuery.isLoading}
          isError={groupsQuery.isError}
          hasNextPage={hasNextPage}
          isFetchNextPageError={isFetchNextPageError}
          isFetchingNextPage={isFetchingNextPage}
          loadMoreRef={loadMoreRef}
          selectedIds={selectedIds}
          onRetry={() => {
            void groupsQuery.refetch()
          }}
          onLoadMore={() => {
            void fetchNextPage()
          }}
          onToggle={toggleSelection}
          onInspect={handleInspect}
        />

        {trashMutation.isError && (
          <div
            role="alert"
            className="mt-6 flex items-center gap-2 rounded-md border border-destructive/20 bg-destructive/5 p-4 text-callout text-destructive"
          >
            <AlertCircle className="h-4 w-4 shrink-0" />
            Failed to move the selected media to Trash. Nothing was removed from this view.
          </div>
        )}

        {!groupsQuery.isLoading && selectedIds.size > 0 && (
          <SelectionBar
            selectedCount={selectedIds.size}
            isProcessing={trashMutation.isPending}
            actions={[
              {
                label: 'Move to Trash',
                icon: <Trash2 className="h-4 w-4" />,
                onClick: () => setShowTrashConfirmation(true),
                destructive: true,
              },
            ]}
            onClear={() => setSelectedIds(new Set())}
            onDone={() => setSelectedIds(new Set())}
          />
        )}
      </PageFrame>
      <ManagedLightbox controller={lightbox} />
      {showTrashConfirmation && (
        <ConfirmationDialog
          title={`Move ${selectedIds.size} selected item${selectedIds.size === 1 ? '' : 's'} to Trash?`}
          description="The selected media will leave the duplicate groups and remain recoverable from Trash."
          confirmLabel="Move to Trash"
          isProcessing={trashMutation.isPending}
          destructive
          onConfirm={handleMoveToTrash}
          onCancel={() => setShowTrashConfirmation(false)}
        />
      )}
    </div>
  )
}

interface DuplicateGroupSectionProps {
  group: DuplicateGroup
  selectedIds: Set<number>
  onToggle: (mediaId: number) => void
  onInspect: (media: Media, groupItems: Media[]) => void
}

function DuplicateGroupSection({
  group,
  selectedIds,
  onToggle,
  onInspect,
}: DuplicateGroupSectionProps) {
  const sortedItems = sortByOriginalFilename(group.items)
  const selectedCount = sortedItems.filter((media) => selectedIds.has(media.id)).length

  return (
    <section aria-labelledby={`duplicate-group-${group.clusterId}`} className="space-y-3">
      <div className="hairline-b flex items-baseline justify-between gap-4 pb-2.5">
        <div className="flex items-baseline gap-3">
          <h2 id={`duplicate-group-${group.clusterId}`} className="text-headline text-foreground">
            Similar group {group.clusterId}
          </h2>
          <span className="text-footnote tabular-nums text-muted-foreground">
            {sortedItems.length} items to compare
          </span>
        </div>
        {selectedCount > 0 && (
          <span className="text-footnote font-semibold tabular-nums text-foreground">
            {selectedCount} selected
          </span>
        )}
      </div>
      <div className="grid grid-cols-2 gap-[2px] sm:grid-cols-3 md:grid-cols-4 md:gap-1 lg:grid-cols-5 xl:grid-cols-6 2xl:grid-cols-8">
        {sortedItems.map((media) => (
          <MediaTile
            key={media.id}
            media={media}
            thumbnailUrl={mediaApi.getThumbnailURL(media.id, 'normal')}
            selected={selectedIds.has(media.id)}
            onActivate={() => onInspect(media, sortedItems)}
            activateLabel={`Inspect ${media.originalFilename}`}
            onToggleSelect={() => onToggle(media.id)}
            overlay={`${formatFileSize(media.fileSize)} · ${formatDimensions(media)}`}
          />
        ))}
      </div>
    </section>
  )
}
