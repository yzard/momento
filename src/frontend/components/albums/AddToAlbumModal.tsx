import { useState } from 'react'
import { useMutation, useQueryClient } from '@tanstack/react-query'
import { albumsApi } from '../../api/albums'
import { useAlbums, useCreateAlbum } from '../../hooks/useAlbums'
import { Folder, Plus, Loader2 } from 'lucide-react'
import { cn } from '../../lib/utils'
import { queryKeys } from '../../lib/queryKeys'
import type { Album } from '../../api/types'
import Button from '../ui/Button'
import Dialog from '../ui/Dialog'

interface AddToAlbumModalProps {
  mediaIds: number[]
  onClose: () => void
}

interface AlbumPickerContentProps {
  albums: Album[] | undefined
  isLoading: boolean
  isProcessing: boolean
  errorMessage: string | null
  showNewAlbum: boolean
  newAlbumName: string
  onAlbumSelect: (albumId: number) => void
  onShowNewAlbum: () => void
  onHideNewAlbum: () => void
  onNameChange: (name: string) => void
  onCreate: (event: React.FormEvent) => void
}

function AlbumPickerContent(props: AlbumPickerContentProps) {
  if (props.isLoading)
    return (
      <div className="flex items-center justify-center py-8">
        <Loader2 className="h-6 w-6 animate-spin text-muted-foreground" />
      </div>
    )
  return (
    <>
      {props.errorMessage && (
        <p role="alert" className="mb-3 text-callout text-destructive">
          {props.errorMessage}
        </p>
      )}
      {props.albums && props.albums.length > 0 && (
        <div className="mb-3 divide-y divide-[hsl(var(--separator)/var(--separator-alpha))]">
          {props.albums.map((album) => (
            <button
              key={album.id}
              type="button"
              onClick={() => props.onAlbumSelect(album.id)}
              disabled={props.isProcessing}
              className={cn(
                'flex min-h-11 w-full cursor-pointer items-center gap-3 rounded-sm px-3 py-2.5 text-left text-body transition-colors',
                'hover:bg-[hsl(var(--foreground)/var(--glass-pressed-alpha))] disabled:opacity-40'
              )}
            >
              <Folder className="h-5 w-5 shrink-0 glass-secondary" aria-hidden="true" />
              <span className="flex-1 truncate font-medium glass-foreground">{album.name}</span>
            </button>
          ))}
        </div>
      )}
      {!props.showNewAlbum ? (
        <button
          type="button"
          onClick={props.onShowNewAlbum}
          className="flex min-h-11 w-full cursor-pointer items-center gap-3 rounded-sm px-3 py-2.5 text-left text-button glass-foreground transition-colors hover:bg-[hsl(var(--foreground)/var(--glass-pressed-alpha))]"
        >
          <Plus className="h-5 w-5 shrink-0" aria-hidden="true" />
          Create new album
        </button>
      ) : (
        <form onSubmit={props.onCreate} className="space-y-3">
          <input
            type="text"
            value={props.newAlbumName}
            onChange={(event) => props.onNameChange(event.target.value)}
            placeholder="Album name"
            aria-label="Album name"
            autoFocus
            className="h-11 w-full rounded-md bg-secondary px-3.5 text-body text-secondary-foreground placeholder:text-muted-foreground focus:outline-none focus:ring-2 focus:ring-ring"
          />
          <div className="flex justify-end gap-2">
            <Button variant="plain" onClick={props.onHideNewAlbum} disabled={props.isProcessing}>
              Cancel
            </Button>
            <Button
              type="submit"
              variant="filled"
              disabled={!props.newAlbumName.trim() || props.isProcessing}
              loading={props.isProcessing}
            >
              Create & Add
            </Button>
          </div>
        </form>
      )}
    </>
  )
}

export default function AddToAlbumModal({ mediaIds, onClose }: AddToAlbumModalProps) {
  const queryClient = useQueryClient()
  const [newAlbumName, setNewAlbumName] = useState('')
  const [showNewAlbum, setShowNewAlbum] = useState(false)

  const { data: albums, isLoading } = useAlbums()

  const addMutation = useMutation({
    mutationFn: (albumId: number) => albumsApi.addMedia(albumId, mediaIds),
    onSuccess: (_, albumId) => {
      void queryClient.invalidateQueries({ queryKey: queryKeys.mapVersion })
      void queryClient.invalidateQueries({ queryKey: queryKeys.albums.all })
      void queryClient.invalidateQueries({ queryKey: queryKeys.albums.detail(albumId) })
      onClose()
    },
  })

  const createMutation = useCreateAlbum()

  const handleAddToAlbum = (albumId: number) => {
    addMutation.mutate(albumId)
  }

  const handleCreateAndAdd = (e: React.FormEvent) => {
    e.preventDefault()
    const trimmedName = newAlbumName.trim()
    if (trimmedName) {
      createMutation.mutate(
        { name: trimmedName, mediaIds },
        {
          onSuccess: () => onClose(),
        }
      )
    }
  }

  const isProcessing = addMutation.isPending || createMutation.isPending

  const errorMessage = addMutation.isError
    ? 'Could not add the selected media to this album.'
    : createMutation.isError
      ? 'Could not create the album.'
      : null

  return (
    <Dialog
      title="Add to album"
      subtitle={`${mediaIds.length} selected item${mediaIds.length === 1 ? '' : 's'}`}
      showCloseButton
      closeLabel="Close album picker"
      closeDisabled={isProcessing}
      onClose={onClose}
    >
      <div className="max-h-80 overflow-y-auto">
        <AlbumPickerContent
          albums={albums}
          isLoading={isLoading}
          isProcessing={isProcessing}
          errorMessage={errorMessage}
          showNewAlbum={showNewAlbum}
          newAlbumName={newAlbumName}
          onAlbumSelect={handleAddToAlbum}
          onShowNewAlbum={() => setShowNewAlbum(true)}
          onHideNewAlbum={() => setShowNewAlbum(false)}
          onNameChange={setNewAlbumName}
          onCreate={handleCreateAndAdd}
        />
      </div>
    </Dialog>
  )
}
