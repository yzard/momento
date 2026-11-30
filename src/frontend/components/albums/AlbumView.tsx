import { useState, useEffect, useRef } from 'react'
import { AlertCircle, ArrowLeft, FolderX, ImageOff } from 'lucide-react'
import { mediaApi } from '../../api/media'
import type { Media } from '../../api/types'
import { useAlbum, useRemoveAlbumMedia, useReorderAlbum } from '../../hooks/useAlbums'
import { useMediaSelection } from '../../hooks/useMediaSelection'
import ConfirmationDialog from '../common/ConfirmationDialog'
import { PageTitleBar } from '../layout/PageLayout'
import Button from '../ui/Button'
import MediaTile from '../ui/MediaTile'
import PageState from '../ui/PageState'
import SelectionBar, { MediaSelectButton } from '../ui/SelectionBar'

interface AlbumViewProps {
  albumId: number
  onBack: () => void
  onPhotoClick: (media: Media, allMedia: Media[]) => void
}

function useAlbumOrdering(
  albumId: number,
  albumMedia: Media[] | undefined,
  selectionMode: boolean
) {
  const reorderAlbum = useReorderAlbum()
  const [items, setItems] = useState<Media[]>([])
  const [draggedId, setDraggedId] = useState<number | null>(null)
  const [error, setError] = useState<string | null>(null)
  const itemsRef = useRef<Media[]>([])
  const confirmedItemsRef = useRef<Media[]>([])
  const inFlightRef = useRef(false)
  const droppedRef = useRef(false)

  useEffect(() => {
    if (!albumMedia || draggedId !== null || inFlightRef.current) return
    itemsRef.current = albumMedia
    confirmedItemsRef.current = albumMedia
    setItems(albumMedia)
  }, [albumMedia, draggedId])

  const dragStart = (event: React.DragEvent, mediaId: number) => {
    if (selectionMode) return
    droppedRef.current = false
    setDraggedId(mediaId)
    event.dataTransfer.effectAllowed = 'move'
  }
  const dragOver = (event: React.DragEvent, targetId: number) => {
    event.preventDefault()
    if (selectionMode || draggedId === null || draggedId === targetId) return
    const nextItems = moveAlbumMedia(itemsRef.current, draggedId, targetId)
    itemsRef.current = nextItems
    setItems(nextItems)
  }
  const drop = (event: React.DragEvent) => {
    event.preventDefault()
    if (selectionMode || draggedId === null || itemsRef.current.length === 0 || inFlightRef.current)
      return
    droppedRef.current = true
    const desiredItems = itemsRef.current
    const confirmedItems = confirmedItemsRef.current
    setDraggedId(null)
    if (desiredItems.every((item, index) => item.id === confirmedItems[index]?.id)) return
    inFlightRef.current = true
    setError(null)
    void reorderAlbum
      .mutateAsync({ albumId, mediaIds: desiredItems.map((item) => item.id) })
      .then(() => {
        confirmedItemsRef.current = desiredItems
      })
      .catch(() => {
        itemsRef.current = confirmedItems
        setItems(confirmedItems)
        setError('Could not save the album order.')
      })
      .finally(() => {
        inFlightRef.current = false
      })
  }
  const dragEnd = () => {
    if (droppedRef.current) {
      droppedRef.current = false
      return
    }
    setDraggedId(null)
    if (!inFlightRef.current) {
      itemsRef.current = confirmedItemsRef.current
      setItems(confirmedItemsRef.current)
    }
  }
  const removeItems = (mediaIds: ReadonlySet<number>) => {
    const remainingItems = itemsRef.current.filter((item) => !mediaIds.has(item.id))
    itemsRef.current = remainingItems
    confirmedItemsRef.current = remainingItems
    setItems(remainingItems)
  }
  return { items, draggedId, error, dragStart, dragOver, drop, dragEnd, removeItems }
}

interface AlbumHeaderProps {
  name: string
  description: string | null
  itemCount: number
  selectionMode: boolean
  onBack: () => void
  onStartSelection: () => void
}

function AlbumHeader(props: AlbumHeaderProps) {
  return (
    <PageTitleBar className="flex flex-col gap-4">
      <div className="flex items-center gap-2">
        <Button variant="plain" size="icon" onClick={props.onBack} aria-label="Back to Albums">
          <ArrowLeft className="h-5 w-5" aria-hidden="true" />
        </Button>
        <button
          type="button"
          onClick={props.onBack}
          className="cursor-pointer text-callout font-medium text-muted-foreground transition-colors hover:text-foreground"
        >
          Back to Albums
        </button>
      </div>
      <div className="flex flex-col gap-2">
        <div className="flex flex-wrap items-center justify-between gap-3">
          <h1 className="text-title text-foreground">{props.name}</h1>
          {!props.selectionMode && <MediaSelectButton onClick={props.onStartSelection} />}
        </div>
        <div className="flex items-center gap-3 text-footnote text-muted-foreground">
          <span className="tabular-nums">{props.itemCount} items</span>
          {props.description && <span>{props.description}</span>}
        </div>
      </div>
    </PageTitleBar>
  )
}

interface AlbumMediaGridProps {
  items: Media[]
  draggedId: number | null
  selectionMode: boolean
  selectedMediaIds: ReadonlySet<number>
  onToggleSelection: (mediaId: number) => void
  onPhotoClick: (media: Media, allMedia: Media[]) => void
  onDragStart: (event: React.DragEvent, mediaId: number) => void
  onDragOver: (event: React.DragEvent, mediaId: number) => void
  onDrop: (event: React.DragEvent) => void
  onDragEnd: () => void
}

function AlbumMediaGrid(props: AlbumMediaGridProps) {
  if (props.items.length === 0) {
    return (
      <PageState
        kind="empty"
        icon={<ImageOff />}
        title="No photos in this album yet"
        description="Add photos from your timeline to populate this album."
      />
    )
  }

  return (
    <div className="grid grid-cols-3 gap-[2px] sm:grid-cols-4 md:grid-cols-5 md:gap-1 lg:grid-cols-6 xl:grid-cols-8">
      {props.items.map((item) => (
        <MediaTile
          key={item.id}
          media={item}
          thumbnailUrl={mediaApi.getThumbnailURL(item.id, 'normal')}
          selected={props.selectionMode ? props.selectedMediaIds.has(item.id) : null}
          onActivate={props.selectionMode ? null : () => props.onPhotoClick(item, props.items)}
          onToggleSelect={props.selectionMode ? () => props.onToggleSelection(item.id) : null}
          dragProps={{
            draggable: !props.selectionMode,
            isDragged: props.draggedId === item.id,
            onDragStart: (event) => props.onDragStart(event, item.id),
            onDragOver: (event) => props.onDragOver(event, item.id),
            onDrop: props.onDrop,
            onDragEnd: props.onDragEnd,
          }}
        />
      ))}
    </div>
  )
}

export default function AlbumView({ albumId, onBack, onPhotoClick }: AlbumViewProps) {
  const { data: album, isLoading, error } = useAlbum(albumId)
  const removeAlbumMedia = useRemoveAlbumMedia()
  const [removeError, setRemoveError] = useState<string | null>(null)
  const [showRemoveConfirmation, setShowRemoveConfirmation] = useState(false)
  const {
    selectionMode,
    selectedMediaIds,
    startSelection,
    clearSelection,
    cancelSelection,
    toggleSelection,
  } = useMediaSelection()
  const ordering = useAlbumOrdering(albumId, album?.media, selectionMode)

  useEffect(() => {
    cancelSelection()
    setShowRemoveConfirmation(false)
    setRemoveError(null)
  }, [albumId, cancelSelection])

  const handleRemoveSelected = () => {
    if (selectedMediaIds.size === 0 || removeAlbumMedia.isPending) return
    const mediaIds = Array.from(selectedMediaIds)
    const removedMediaIds = new Set(selectedMediaIds)
    setRemoveError(null)
    removeAlbumMedia.mutate(
      { albumId, mediaIds },
      {
        onSuccess: () => {
          ordering.removeItems(removedMediaIds)
          setShowRemoveConfirmation(false)
          cancelSelection()
        },
        onError: () => {
          setShowRemoveConfirmation(false)
          setRemoveError(
            'Could not remove the selected media from this album. Nothing was removed.'
          )
        },
      }
    )
  }

  if (isLoading) {
    return <PageState kind="loading" title="Loading album" description="Loading album..." />
  }

  if (error || !album) {
    return (
      <PageState
        kind="error"
        icon={<AlertCircle />}
        title="Unable to load album"
        description="The album could not be retrieved."
        action={
          <Button variant="tinted" onClick={onBack}>
            Go back
          </Button>
        }
      />
    )
  }

  return (
    <div className={selectionMode ? 'animate-fade-in pb-24' : 'animate-fade-in'}>
      <AlbumHeader
        name={album.name}
        description={album.description}
        itemCount={ordering.items.length}
        selectionMode={selectionMode}
        onBack={onBack}
        onStartSelection={startSelection}
      />

      <AlbumMediaGrid
        items={ordering.items}
        draggedId={ordering.draggedId}
        selectionMode={selectionMode}
        selectedMediaIds={selectedMediaIds}
        onToggleSelection={toggleSelection}
        onPhotoClick={onPhotoClick}
        onDragStart={ordering.dragStart}
        onDragOver={ordering.dragOver}
        onDrop={ordering.drop}
        onDragEnd={ordering.dragEnd}
      />
      {ordering.error && (
        <p role="alert" className="mt-4 text-callout text-destructive">
          {ordering.error}
        </p>
      )}
      {removeError && (
        <p role="alert" className="mt-4 text-callout text-destructive">
          {removeError}
        </p>
      )}
      {selectionMode && (
        <SelectionBar
          selectedCount={selectedMediaIds.size}
          isProcessing={removeAlbumMedia.isPending}
          actions={[
            {
              label: 'Remove from album',
              icon: <FolderX className="h-4 w-4" />,
              onClick: () => setShowRemoveConfirmation(true),
              disabled: selectedMediaIds.size === 0,
            },
          ]}
          onClear={clearSelection}
          onDone={cancelSelection}
        />
      )}
      {showRemoveConfirmation && (
        <ConfirmationDialog
          title={`Remove ${selectedMediaIds.size} selected item${selectedMediaIds.size === 1 ? '' : 's'}?`}
          description="The selected media will remain in your library and other albums."
          confirmLabel="Remove from album"
          isProcessing={removeAlbumMedia.isPending}
          destructive={false}
          onConfirm={handleRemoveSelected}
          onCancel={() => setShowRemoveConfirmation(false)}
        />
      )}
    </div>
  )
}

function moveAlbumMedia(items: Media[], draggedId: number, targetId: number): Media[] {
  const draggedIndex = items.findIndex((item) => item.id === draggedId)
  const targetIndex = items.findIndex((item) => item.id === targetId)
  if (draggedIndex === -1 || targetIndex === -1 || draggedIndex === targetIndex) return items

  const nextItems = [...items]
  const [draggedItem] = nextItems.splice(draggedIndex, 1)
  if (!draggedItem) return items
  nextItems.splice(targetIndex, 0, draggedItem)
  return nextItems
}
