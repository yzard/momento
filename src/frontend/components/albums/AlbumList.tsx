import { useMemo, useState } from 'react'
import { AlertCircle, Folder, FolderPlus, Plus, X } from 'lucide-react'
import { mediaApi } from '../../api/media'
import type { Album } from '../../api/types'
import { useAlbums, useCreateAlbum, useDeleteAlbum } from '../../hooks/useAlbums'
import ConfirmationDialog from '../common/ConfirmationDialog'
import { PageHeader } from '../layout/PageLayout'
import Button from '../ui/Button'
import CollectionCard from '../ui/CollectionCard'
import Dialog from '../ui/Dialog'
import PageState from '../ui/PageState'

interface AlbumListProps {
  onAlbumClick: (album: Album) => void
}

function memoryCountLabel(mediaCount: number): string {
  return `${mediaCount} ${mediaCount === 1 ? 'memory' : 'memories'}`
}

function CreateAlbumDialog({
  name,
  isPending,
  onNameChange,
  onCreate,
  onClose,
}: {
  name: string
  isPending: boolean
  onNameChange: (name: string) => void
  onCreate: () => void
  onClose: () => void
}) {
  return (
    <Dialog
      title="New Album"
      description="Give your collection a meaningful name."
      closeDisabled={isPending}
      onClose={onClose}
      footer={
        <>
          <Button variant="plain" onClick={onClose} disabled={isPending}>
            Cancel
          </Button>
          <Button
            variant="filled"
            onClick={onCreate}
            disabled={!name.trim() || isPending}
            loading={isPending}
          >
            {isPending ? 'Creating...' : 'Create Album'}
          </Button>
        </>
      }
    >
      <input
        type="text"
        value={name}
        onChange={(event) => onNameChange(event.target.value)}
        placeholder="e.g. Summer Vacation 2024"
        aria-label="Album name"
        className="h-11 w-full rounded-md bg-secondary px-3.5 text-body text-secondary-foreground placeholder:text-muted-foreground focus:outline-none focus:ring-2 focus:ring-ring"
        autoFocus
        onKeyDown={(event) => {
          if (event.key === 'Enter') onCreate()
        }}
      />
    </Dialog>
  )
}

function AlbumCollection({
  albums,
  coverUrls,
  onAlbumClick,
  onDelete,
  onCreate,
}: {
  albums: Album[]
  coverUrls: Map<number, string>
  onAlbumClick: (album: Album) => void
  onDelete: (albumId: number) => void
  onCreate: () => void
}) {
  if (albums.length === 0) {
    return (
      <PageState
        kind="empty"
        icon={<FolderPlus />}
        title="No albums yet"
        description="Create one to organize your photos."
        action={
          <Button variant="tinted" onClick={onCreate}>
            Create your first album
          </Button>
        }
      />
    )
  }

  return (
    <div className="grid grid-cols-2 gap-4 sm:grid-cols-3 sm:gap-5 md:grid-cols-4 lg:grid-cols-5 xl:grid-cols-6 2xl:grid-cols-8">
      {albums.map((album) => {
        const thumbnailUrls = album.thumbnailMediaIds.map(
          (mediaId) => coverUrls.get(mediaId) ?? null
        )
        return (
          <CollectionCard
            key={album.id}
            title={album.name}
            subtitle={null}
            count={album.mediaCount}
            countText={memoryCountLabel(album.mediaCount)}
            coverUrl={thumbnailUrls[0] ?? null}
            coverUrls={thumbnailUrls}
            coverRefs={album.thumbnailMediaIds.map((mediaId, index) => ({
              mediaId,
              assetVersion:
                album.thumbnailAssetVersions?.[index] ??
                (mediaId === album.coverMediaId ? album.coverAssetVersion : null),
            }))}
            fallbackIcon={<Folder className="h-10 w-10 text-muted-foreground/50" />}
            aspect="square"
            ariaLabel={`${album.name}, ${memoryCountLabel(album.mediaCount)}`}
            headingLevel="h3"
            onActivate={() => onAlbumClick(album)}
            trailingAction={
              <button
                type="button"
                onClick={(event) => {
                  event.stopPropagation()
                  onDelete(album.id)
                }}
                className="scrim-media press flex h-8 w-8 cursor-pointer items-center justify-center rounded-full transition-colors hover:bg-destructive focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-ring"
                aria-label={`Delete ${album.name}`}
                title="Delete album"
              >
                <X className="h-4 w-4" aria-hidden="true" strokeWidth={2} />
              </button>
            }
          />
        )
      })}
    </div>
  )
}

export default function AlbumList({ onAlbumClick }: AlbumListProps) {
  const { data: albums, isLoading, error } = useAlbums()
  const createAlbum = useCreateAlbum()
  const deleteAlbum = useDeleteAlbum()
  const [showCreateModal, setShowCreateModal] = useState(false)
  const [pendingDeleteAlbumId, setPendingDeleteAlbumId] = useState<number | null>(null)
  const [newAlbumName, setNewAlbumName] = useState('')
  const coverUrls = useMemo(
    () =>
      new Map<number, string>(
        (albums?.flatMap((album) => album.thumbnailMediaIds) ?? []).map((mediaId) => [
          mediaId,
          mediaApi.getThumbnailURL(mediaId, 'normal'),
        ])
      ),
    [albums]
  )

  const handleCreate = async () => {
    if (!newAlbumName.trim()) return
    await createAlbum.mutateAsync({ name: newAlbumName.trim(), mediaIds: [] })
    setNewAlbumName('')
    setShowCreateModal(false)
  }

  const handleDelete = async (albumId: number) => {
    await deleteAlbum.mutateAsync(albumId)
  }

  if (isLoading) {
    return <PageState kind="loading" title="Loading albums" description="Loading your albums..." />
  }

  if (error) {
    return (
      <PageState
        kind="error"
        icon={<AlertCircle />}
        title="Unable to load albums"
        description="Try again later."
      />
    )
  }

  return (
    <div className="animate-fade-in">
      <PageHeader
        title="Albums"
        description="Organize your favorite moments."
        actions={
          <Button
            variant="filled"
            icon={<Plus className="h-4 w-4" strokeWidth={2} />}
            onClick={() => setShowCreateModal(true)}
          >
            Create Album
          </Button>
        }
      />

      <AlbumCollection
        albums={albums ?? []}
        coverUrls={coverUrls}
        onAlbumClick={onAlbumClick}
        onDelete={setPendingDeleteAlbumId}
        onCreate={() => setShowCreateModal(true)}
      />

      {showCreateModal && (
        <CreateAlbumDialog
          name={newAlbumName}
          isPending={createAlbum.isPending}
          onNameChange={setNewAlbumName}
          onCreate={() => void handleCreate()}
          onClose={() => setShowCreateModal(false)}
        />
      )}
      {pendingDeleteAlbumId !== null && (
        <ConfirmationDialog
          title="Delete this album?"
          description="The album will be permanently removed. Its photos will remain in your library."
          confirmLabel="Delete album"
          isProcessing={deleteAlbum.isPending}
          destructive
          onConfirm={() => {
            void handleDelete(pendingDeleteAlbumId).finally(() => setPendingDeleteAlbumId(null))
          }}
          onCancel={() => setPendingDeleteAlbumId(null)}
        />
      )}
    </div>
  )
}
