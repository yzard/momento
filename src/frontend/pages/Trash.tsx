import { useState } from 'react'
import { useQuery, useMutation, useQueryClient } from '@tanstack/react-query'
import { AlertCircle, RotateCcw, Trash2 } from 'lucide-react'
import { trashApi, type TrashMedia } from '../api/trash'
import ConfirmationDialog from '../components/common/ConfirmationDialog'
import { PageFrame, PageHeader } from '../components/layout/PageLayout'
import Button from '../components/ui/Button'
import MediaTile from '../components/ui/MediaTile'
import PageState from '../components/ui/PageState'
import SelectionBar from '../components/ui/SelectionBar'
import { invalidateMediaConsumers, queryKeys } from '../lib/queryKeys'

type TrashConfirmation = 'selected' | 'all' | null

function formatDaysRemaining(deletedAt: string): string {
  const expiry = new Date(new Date(deletedAt).getTime() + 30 * 24 * 60 * 60 * 1000)
  const daysLeft = Math.ceil((expiry.getTime() - Date.now()) / (24 * 60 * 60 * 1000))
  return daysLeft > 0 ? `${daysLeft} days left` : 'Expiring soon'
}

function useTrashActions(items: TrashMedia[]) {
  const queryClient = useQueryClient()
  const [selectedIds, setSelectedIds] = useState<Set<number>>(new Set())
  const mutationOptions = {
    onSuccess: () => {
      void invalidateMediaConsumers(queryClient)
      setSelectedIds(new Set())
    },
  }
  const restoreMutation = useMutation({ mutationFn: trashApi.restore, ...mutationOptions })
  const deleteMutation = useMutation({ mutationFn: trashApi.permanentlyDelete, ...mutationOptions })
  const emptyMutation = useMutation({ mutationFn: trashApi.emptyTrash, ...mutationOptions })
  const toggle = (id: number) =>
    setSelectedIds((current) => {
      const next = new Set(current)
      if (next.has(id)) next.delete(id)
      else next.add(id)
      return next
    })
  const restore = () => {
    if (selectedIds.size > 0) restoreMutation.mutate(Array.from(selectedIds))
  }
  const permanentlyDelete = async () => {
    if (selectedIds.size > 0) await deleteMutation.mutateAsync(Array.from(selectedIds))
  }
  const empty = async () => {
    await emptyMutation.mutateAsync()
  }
  return {
    selectedIds,
    toggle,
    selectAll: () => setSelectedIds(new Set(items.map((item) => item.id))),
    deselectAll: () => setSelectedIds(new Set()),
    restore,
    permanentlyDelete,
    empty,
    isProcessing: restoreMutation.isPending || deleteMutation.isPending || emptyMutation.isPending,
    hasError: restoreMutation.isError || deleteMutation.isError || emptyMutation.isError,
  }
}

export default function Trash() {
  const { data, isLoading, error } = useQuery({
    queryKey: queryKeys.trash.all,
    queryFn: trashApi.list,
  })

  const items = data?.items ?? []
  const actions = useTrashActions(items)
  const [confirmation, setConfirmation] = useState<TrashConfirmation>(null)

  return (
    <div className="flex-1 overflow-y-auto scrollbar-thin scrollbar-thumb-muted-foreground/20 scrollbar-track-transparent">
      <PageFrame
        className={actions.selectedIds.size > 0 ? 'animate-fade-in pb-28' : 'animate-fade-in'}
      >
        <PageHeader
          title="Trash"
          description="Items are automatically deleted after 30 days."
          actions={
            !isLoading && !error && items.length > 0 ? (
              <div className="flex flex-wrap items-center gap-2">
                <Button variant="plain" onClick={actions.selectAll} disabled={actions.isProcessing}>
                  Select All
                </Button>
                <Button
                  variant="destructive"
                  icon={<Trash2 className="h-4 w-4" />}
                  onClick={() => setConfirmation('all')}
                  disabled={actions.isProcessing}
                >
                  Empty Trash
                </Button>
              </div>
            ) : null
          }
        />

        {isLoading ? (
          <PageState
            kind="loading"
            title="Loading Trash"
            description="Retrieving recently deleted media..."
          />
        ) : error ? (
          <PageState
            kind="error"
            icon={<AlertCircle />}
            title="Unable to load Trash"
            description="Try the request again. Deleted media has not changed."
          />
        ) : items.length === 0 ? (
          <PageState
            kind="empty"
            icon={<Trash2 />}
            title="Trash is empty"
            description="Deleted items will appear here"
          />
        ) : (
          <div className="grid grid-cols-2 gap-[2px] sm:grid-cols-3 md:grid-cols-4 md:gap-1 lg:grid-cols-5 xl:grid-cols-6 2xl:grid-cols-8">
            {items.map((item) => (
              <MediaTile
                key={item.id}
                media={item}
                thumbnailUrl={trashApi.getThumbnailURL(item.id)}
                selected={actions.selectedIds.has(item.id)}
                onActivate={null}
                onToggleSelect={() => actions.toggle(item.id)}
                overlay={
                  <span className="flex items-center gap-1.5">
                    <span className="truncate">{item.originalFilename}</span>
                    <span aria-hidden="true">·</span>
                    <span className="shrink-0">{formatDaysRemaining(item.deletedAt)}</span>
                  </span>
                }
              />
            ))}
          </div>
        )}
        {actions.hasError && (
          <p
            role="alert"
            className="mt-6 rounded-md bg-destructive/10 px-4 py-3 text-callout text-destructive"
          >
            The Trash operation failed. No unconfirmed changes were applied.
          </p>
        )}
      </PageFrame>
      {actions.selectedIds.size > 0 && (
        <SelectionBar
          selectedCount={actions.selectedIds.size}
          isProcessing={actions.isProcessing}
          actions={[
            {
              label: 'Restore',
              icon: <RotateCcw className="h-4 w-4" />,
              onClick: actions.restore,
            },
            {
              label: 'Delete Forever',
              icon: <Trash2 className="h-4 w-4" />,
              onClick: () => setConfirmation('selected'),
              destructive: true,
            },
          ]}
          onClear={actions.deselectAll}
          onDone={actions.deselectAll}
        />
      )}
      {confirmation && (
        <ConfirmationDialog
          title={
            confirmation === 'all'
              ? 'Permanently empty Trash?'
              : `Permanently delete ${actions.selectedIds.size} selected item${actions.selectedIds.size === 1 ? '' : 's'}?`
          }
          description="This operation cannot be undone. The original files will be permanently removed."
          confirmLabel={confirmation === 'all' ? 'Empty Trash' : 'Delete forever'}
          isProcessing={actions.isProcessing}
          destructive
          onConfirm={() => {
            const operation = confirmation === 'all' ? actions.empty() : actions.permanentlyDelete()
            void operation.finally(() => setConfirmation(null))
          }}
          onCancel={() => setConfirmation(null)}
        />
      )}
    </div>
  )
}
