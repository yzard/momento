import FaceCropImage from '../../components/faces/FaceCropImage'
import { useCallback, useMemo, useRef, useState, type RefObject } from 'react'
import { useInfiniteQuery, useMutation, useQueryClient } from '@tanstack/react-query'
import { AlertCircle, Loader2, Merge, UsersRound, UserX } from 'lucide-react'
import { useParams } from 'react-router-dom'
import { facesApi, type FaceGroup } from '../../api/faces'
import { PageFrame, PageHeader } from '../../components/layout/PageLayout'
import Button from '../../components/ui/Button'
import CollectionCard from '../../components/ui/CollectionCard'
import PageState from '../../components/ui/PageState'
import SelectionBar from '../../components/ui/SelectionBar'
import { useAuth } from '../../hooks/useAuth'
import { useCollectionScrollAnchor } from '../../hooks/useCollectionScrollAnchor'
import { useInfiniteScroll } from '../../hooks/useInfiniteScroll'
import { queryKeys } from '../../lib/queryKeys'

function FaceGroupsStatus({
  loading,
  failed,
  groupCount,
  onRetry,
}: {
  loading: boolean
  failed: boolean
  groupCount: number
  onRetry: () => void
}) {
  if (loading) {
    return (
      <PageState
        kind="loading"
        title="Loading face groups"
        description="Finding recognized people in your library..."
      />
    )
  }
  if (failed) {
    return (
      <PageState
        kind="error"
        icon={<AlertCircle />}
        title="Unable to load face groups"
        description="Try the request again. Existing face groups have not changed."
        action={
          <Button variant="tinted" onClick={onRetry}>
            Try again
          </Button>
        }
      />
    )
  }
  if (groupCount > 0) return null

  return (
    <PageState
      kind="empty"
      icon={<UsersRound />}
      title="No face groups"
      description="Run Face Detection from the admin AI panel to recognize people in your library."
    />
  )
}

function FaceGroupCard({
  revision,
  active,
  group,
  selected,
  selectable,
  onToggle,
}: {
  revision: number
  active: boolean
  group: FaceGroup
  selected: boolean
  selectable: boolean
  onToggle: () => void
}) {
  const [retryVersion, setRetryVersion] = useState(0)
  const [failedURL, setFailedURL] = useState<string | null>(null)
  const identity = JSON.stringify([
    group.representativeFaceId,
    group.representativeCropVersion ?? revision,
    retryVersion,
  ])
  const thumbnailFailed = failedURL === identity
  const onError = useCallback(() => setFailedURL(identity), [identity])

  return (
    <CollectionCard
      collectionKey={group.faceGroupId}
      to={`/faces/${group.faceGroupId}`}
      linkState={{ collectionBackground: true }}
      ariaLabel={`Face group ${group.faceGroupId}, ${group.mediaCount} media`}
      aspect="square"
      title={null}
      subtitle={null}
      count={group.mediaCount}
      coverUrl={null}
      coverImage={
        <FaceCropImage
          source={group}
          active={active}
          revision={revision}
          retry={retryVersion}
          onError={onError}
          className="h-full w-full object-cover"
          alt=""
        />
      }
      coverFailed={thumbnailFailed}
      retryOverlay={
        thumbnailFailed ? (
          <button
            type="button"
            aria-label={`Retry thumbnail for face group ${group.faceGroupId}`}
            onClick={() => setRetryVersion((value) => value + 1)}
            className="absolute inset-x-2 top-1/2 -translate-y-1/2 cursor-pointer rounded-sm bg-background/90 px-2 py-3 text-callout text-foreground"
          >
            Retry thumbnail
          </button>
        ) : null
      }
      selected={selectable ? selected : null}
      onToggleSelect={selectable ? onToggle : undefined}
      selectLabel={`${selected ? 'Deselect' : 'Select'} face group ${group.faceGroupId}`}
    />
  )
}

function FaceGroupGrid({
  revisions,
  active,
  groups,
  selectedGroupIds,
  selectable,
  onToggle,
}: {
  active: boolean
  revisions: ReadonlyMap<number, number>
  groups: FaceGroup[]
  selectedGroupIds: ReadonlySet<number>
  selectable: boolean
  onToggle: (faceGroupId: number) => void
}) {
  if (groups.length === 0) return null

  return (
    <div className="grid grid-cols-2 gap-4 sm:grid-cols-3 md:grid-cols-4 lg:grid-cols-5 xl:grid-cols-6 2xl:grid-cols-8">
      {groups.map((group) => (
        <FaceGroupCard
          key={group.faceGroupId}
          group={group}
          active={active}
          revision={revisions.get(group.faceGroupId) ?? 0}
          selected={selectedGroupIds.has(group.faceGroupId)}
          selectable={selectable}
          onToggle={() => onToggle(group.faceGroupId)}
        />
      ))}
    </div>
  )
}

function FaceGroupPagination({
  loadMoreReference,
  loading,
  failed,
  onRetry,
}: {
  loadMoreReference: RefObject<HTMLDivElement>
  loading: boolean
  failed: boolean
  onRetry: () => void
}) {
  return (
    <>
      <div
        ref={loadMoreReference}
        className="flex min-h-16 items-center justify-center"
        aria-hidden={!loading}
      >
        {loading && (
          <Loader2
            className="h-5 w-5 animate-spin text-muted-foreground"
            aria-label="Loading more face groups"
          />
        )}
      </div>
      {failed && (
        <div className="flex justify-center">
          <Button variant="tinted" onClick={onRetry}>
            Retry loading face groups
          </Button>
        </div>
      )}
    </>
  )
}

export default function FaceGroupList({
  thumbnailRevisions,
  refreshThumbnails,
}: {
  thumbnailRevisions: ReadonlyMap<number, number>
  refreshThumbnails: (groupIds: readonly number[]) => void
}) {
  const active = !useParams().faceGroupId
  const { user } = useAuth()
  const queryClient = useQueryClient()
  const [selectedGroupIds, setSelectedGroupIds] = useState<Set<number>>(new Set())
  const rejectionRequest = useMemo(
    () => ({
      requestId: crypto.randomUUID(),
      groupIds: [...selectedGroupIds],
      faceGroupId: null,
      faceIds: [],
    }),
    [selectedGroupIds]
  )
  const scrollContainerRef = useRef<HTMLDivElement>(null)
  const loadMoreRef = useRef<HTMLDivElement>(null)
  const groupsQuery = useInfiniteQuery({
    queryKey: queryKeys.faces.groups,
    initialPageParam: null as string | null,
    queryFn: ({ pageParam }) => facesApi.listGroups({ cursor: pageParam, limit: 100 }),
    getNextPageParam: (lastPage) =>
      lastPage.hasMore && lastPage.nextCursor ? lastPage.nextCursor : undefined,
  })
  useCollectionScrollAnchor(scrollContainerRef, groupsQuery.dataUpdatedAt)
  const { fetchNextPage, hasNextPage, isFetchNextPageError, isFetchingNextPage } = groupsQuery
  const groups = groupsQuery.data?.pages.flatMap((page) => page.groups) ?? []
  const mergeMutation = useMutation({
    mutationFn: facesApi.mergeGroups,
    onSuccess: async (response) => {
      setSelectedGroupIds(new Set())
      await queryClient.invalidateQueries({ queryKey: queryKeys.faces.all })
      refreshThumbnails([response.group.faceGroupId])
    },
  })

  const rejectMutation = useMutation({
    mutationFn: facesApi.reject,
    onSuccess: async (_response, request) => {
      setSelectedGroupIds(new Set())
      await queryClient.invalidateQueries({ queryKey: queryKeys.faces.all })
      refreshThumbnails(request.groupIds)
    },
  })
  const rejectSelected = () => {
    if (
      !window.confirm(
        'Mark the selected groups as not faces for everyone? This does not delete media. Only Clean AI Face Data can reset these exclusions.'
      )
    )
      return
    rejectMutation.mutate(rejectionRequest)
  }
  const toggleSelection = (faceGroupId: number) => {
    setSelectedGroupIds((currentGroupIds) => {
      const nextGroupIds = new Set(currentGroupIds)
      if (nextGroupIds.has(faceGroupId)) {
        nextGroupIds.delete(faceGroupId)
      } else {
        nextGroupIds.add(faceGroupId)
      }
      return nextGroupIds
    })
  }

  const handleMerge = () => {
    if (selectedGroupIds.size < 2) return
    mergeMutation.mutate({ faceGroupIds: Array.from(selectedGroupIds) })
  }

  useInfiniteScroll({
    scrollContainerRef,
    loadMoreRef,
    hasNextPage: active && hasNextPage,
    isFetchingNextPage,
    isFetchNextPageError,
    fetchNextPage,
  })

  const pending = mergeMutation.isPending || rejectMutation.isPending

  return (
    <div
      ref={scrollContainerRef}
      className="flex-1 overflow-y-auto scrollbar-thin scrollbar-thumb-muted-foreground/20 scrollbar-track-transparent"
    >
      <PageFrame
        className={selectedGroupIds.size > 0 ? 'animate-fade-in pb-28' : 'animate-fade-in'}
      >
        <PageHeader
          title="Faces"
          description="People recognized across your library."
          actions={
            user?.role === 'admin' && groupsQuery.data ? (
              <span className="text-footnote tabular-nums text-muted-foreground">
                {groups.length} groups loaded
              </span>
            ) : null
          }
        />

        <FaceGroupsStatus
          loading={groupsQuery.isLoading}
          failed={groupsQuery.isError}
          groupCount={groups.length}
          onRetry={() => void groupsQuery.refetch()}
        />
        <FaceGroupGrid
          revisions={thumbnailRevisions}
          active={active}
          groups={groups}
          selectedGroupIds={selectedGroupIds}
          selectable={user?.role === 'admin'}
          onToggle={toggleSelection}
        />
        <FaceGroupPagination
          loadMoreReference={loadMoreRef}
          loading={isFetchingNextPage}
          failed={isFetchNextPageError}
          onRetry={() => void fetchNextPage()}
        />

        {(mergeMutation.isError || rejectMutation.isError) && (
          <p role="alert" className="mt-6 flex items-center gap-2 text-callout text-destructive">
            <AlertCircle className="h-4 w-4" />
            Unable to update the selected face groups.
          </p>
        )}
        {user?.role === 'admin' && selectedGroupIds.size > 0 && (
          <SelectionBar
            selectedCount={selectedGroupIds.size}
            isProcessing={pending}
            leadingContent={
              <div className="hidden max-w-[160px] gap-1.5 overflow-x-auto sm:flex">
                {groups
                  .filter((group) => selectedGroupIds.has(group.faceGroupId))
                  .map((group) => (
                    <button
                      key={group.faceGroupId}
                      type="button"
                      disabled={pending}
                      onClick={() => toggleSelection(group.faceGroupId)}
                      aria-label={`Deselect face group ${group.faceGroupId}`}
                      className="shrink-0 cursor-pointer overflow-hidden rounded-tile"
                    >
                      <FaceCropImage
                        className="h-8 w-8 max-w-none object-cover"
                        source={group}
                        active={active}
                        revision={thumbnailRevisions.get(group.faceGroupId)}
                        alt={`Face group ${group.faceGroupId}`}
                      />
                    </button>
                  ))}
              </div>
            }
            actions={[
              {
                label: 'Not a face',
                icon: <UserX className="h-4 w-4" />,
                onClick: rejectSelected,
                destructive: true,
              },
              {
                label: 'Merge groups',
                icon: <Merge className="h-4 w-4" />,
                onClick: handleMerge,
                disabled: selectedGroupIds.size < 2,
              },
            ]}
            onClear={() => setSelectedGroupIds(new Set())}
            onDone={() => setSelectedGroupIds(new Set())}
          />
        )}
      </PageFrame>
    </div>
  )
}
