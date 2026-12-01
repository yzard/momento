import { scheduler } from '../lib/mediaLoading/loadScheduler'
import { useEffect, useRef, useState } from 'react'
import { useMutation, useQueryClient } from '@tanstack/react-query'
import { useSearchParams } from 'react-router-dom'
import TimelineView from '../components/timeline/TimelineView'
import ManagedLightbox from '../components/viewer/ManagedLightbox'
import AddToAlbumModal from '../components/albums/AddToAlbumModal'
import ConfirmationDialog from '../components/common/ConfirmationDialog'
import { PageHeader } from '../components/layout/PageLayout'
import Button from '../components/ui/Button'
import GlassSurface from '../components/ui/GlassSurface'
import SearchField from '../components/ui/SearchField'
import SelectionBar, { MediaSelectButton } from '../components/ui/SelectionBar'
import {
  mediaApi,
  type GroupBy,
  type MediaTypeFilter,
  type TimelineClassification,
} from '../api/media'
import type { Media } from '../api/types'
import { Calendar, Check, ChevronDown, FolderPlus, Trash2 } from 'lucide-react'
import { useMediaSelection } from '../hooks/useMediaSelection'
import { invalidateMediaConsumers } from '../lib/queryKeys'
import { timelinePresentation } from '../lib/timelinePresentation'
import { useLightbox } from '../hooks/useLightbox'

const groupByOptions: { value: GroupBy; label: string }[] = [
  { value: 'day', label: 'Day' },
  { value: 'week', label: 'Week' },
  { value: 'month', label: 'Month' },
  { value: 'year', label: 'Year' },
]

interface TimelineProps {
  mediaType: MediaTypeFilter | null
  classification: TimelineClassification | null
}

function useTimelineSearch() {
  const [searchParams, setSearchParams] = useSearchParams()
  const searchParameter = searchParams.get('search') ?? ''
  const [searchInput, setSearchInput] = useState(searchParameter)
  const [search, setSearch] = useState(searchParameter)
  const lastSyncedParameterRef = useRef(searchParameter)

  useEffect(() => {
    if (searchParameter === lastSyncedParameterRef.current) return
    lastSyncedParameterRef.current = searchParameter
    setSearchInput(searchParameter)
    setSearch(searchParameter)
  }, [searchParameter])

  useEffect(() => {
    const timeoutId = window.setTimeout(() => {
      const normalizedSearch = searchInput.trim()
      lastSyncedParameterRef.current = normalizedSearch
      setSearch(normalizedSearch)
      setSearchParams(
        (currentParams) => {
          if ((currentParams.get('search') ?? '') === normalizedSearch) return currentParams
          const nextParams = new URLSearchParams(currentParams)
          if (normalizedSearch) nextParams.set('search', normalizedSearch)
          else nextParams.delete('search')
          return nextParams
        },
        { replace: true }
      )
    }, 250)
    return () => window.clearTimeout(timeoutId)
  }, [searchInput, setSearchParams])

  return { searchInput, setSearchInput, search }
}

interface TimelineHeaderProps {
  title: string
  searchPlaceholder: string
  searchInput: string
  groupBy: GroupBy
  selectionMode: boolean
  onSearchInputChange: (value: string) => void
  onGroupByChange: (groupBy: GroupBy) => void
  onStartSelection: () => void
}

function TimelineHeader(props: TimelineHeaderProps) {
  const [showGroupByMenu, setShowGroupByMenu] = useState(false)
  const currentGroupByLabel =
    groupByOptions.find((option) => option.value === props.groupBy)?.label ?? 'Day'

  return (
    <PageHeader
      title={props.title}
      description={null}
      actions={
        <div className="flex w-full flex-col gap-3 sm:flex-row sm:items-center sm:justify-end">
          <div className="w-full sm:w-72 lg:w-80 xl:w-96">
            <SearchField
              surface="tinted"
              value={props.searchInput}
              onChange={props.onSearchInputChange}
              placeholder={props.searchPlaceholder}
              ariaLabel="Search media"
            />
          </div>
          <div className="flex items-center justify-end gap-3">
            <div className="relative">
              <Button
                variant="tinted"
                icon={<Calendar className="h-4 w-4" />}
                aria-label={`Group timeline by period: ${currentGroupByLabel}`}
                aria-expanded={showGroupByMenu}
                aria-haspopup="menu"
                onClick={() => setShowGroupByMenu((visible) => !visible)}
              >
                {currentGroupByLabel}
                <ChevronDown className="h-4 w-4" aria-hidden="true" />
              </Button>
              {showGroupByMenu && (
                <>
                  <button
                    type="button"
                    aria-label="Close grouping menu"
                    className="fixed inset-0 z-nav-scrim"
                    onClick={() => setShowGroupByMenu(false)}
                  />
                  <GlassSurface
                    material="thick"
                    role="menu"
                    className="absolute right-0 top-full z-nav mt-2 min-w-[148px] divide-y divide-[hsl(var(--separator)/var(--separator-alpha))] overflow-hidden rounded-md shadow-float"
                  >
                    {groupByOptions.map((option) => {
                      const active = props.groupBy === option.value
                      return (
                        <button
                          key={option.value}
                          type="button"
                          role="menuitemradio"
                          aria-checked={active}
                          onClick={() => {
                            props.onGroupByChange(option.value)
                            setShowGroupByMenu(false)
                          }}
                          className="flex min-h-11 w-full cursor-pointer items-center justify-between gap-3 px-4 text-left text-body glass-foreground transition-colors hover:bg-[hsl(var(--foreground)/var(--glass-pressed-alpha))]"
                        >
                          <span className={active ? 'font-semibold' : undefined}>
                            {option.label}
                          </span>
                          {active ? (
                            <Check className="h-4 w-4 shrink-0" aria-hidden="true" />
                          ) : null}
                        </button>
                      )
                    })}
                  </GlassSurface>
                </>
              )}
            </div>
            {!props.selectionMode && <MediaSelectButton onClick={props.onStartSelection} />}
          </div>
        </div>
      }
    />
  )
}

function useTimelineTrash(
  cancelSelection: () => void,
  closeConfirmation: () => void,
  showError: (message: string) => void
) {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: mediaApi.delete,
    onSuccess: () => {
      void invalidateMediaConsumers(queryClient)
      closeConfirmation()
      cancelSelection()
    },
    onError: () => {
      closeConfirmation()
      showError('Could not move the selected media to Trash. Nothing was removed from this view.')
    },
  })
}

export default function Timeline({ mediaType, classification }: TimelineProps) {
  const lightbox = useLightbox()
  const [showAlbumPicker, setShowAlbumPicker] = useState(false)
  const [showTrashConfirmation, setShowTrashConfirmation] = useState(false)
  const [selectionError, setSelectionError] = useState<string | null>(null)
  const [groupBy, setGroupBy] = useState<GroupBy>('day')
  const { searchInput, setSearchInput, search } = useTimelineSearch()
  const {
    selectionMode,
    selectedMediaIds,
    startSelection,
    clearSelection,
    cancelSelection,
    toggleSelection,
  } = useMediaSelection()

  useEffect(() => {
    cancelSelection()
    setShowAlbumPicker(false)
    setShowTrashConfirmation(false)
    setSelectionError(null)
  }, [cancelSelection, classification, groupBy, mediaType, search])

  useEffect(() => {
    scheduler.beginGeneration()
  }, [classification, groupBy, mediaType, search])
  const deleteMutation = useTimelineTrash(
    cancelSelection,
    () => setShowTrashConfirmation(false),
    setSelectionError
  )

  const handlePhotoClick = (media: Media, allMedia: Media[]) => {
    lightbox.open(
      media.id,
      allMedia.map((item) => item.id),
      allMedia.map((item) => item.assetVersion)
    )
  }

  const { title, searchPlaceholder } = timelinePresentation(mediaType, classification)

  return (
    <div className="flex min-h-0 flex-1 flex-col">
      <TimelineView
        header={
          <TimelineHeader
            title={title}
            searchPlaceholder={searchPlaceholder}
            searchInput={searchInput}
            groupBy={groupBy}
            selectionMode={selectionMode}
            onSearchInputChange={setSearchInput}
            onGroupByChange={setGroupBy}
            onStartSelection={startSelection}
          />
        }
        message={
          selectionError && (
            <p
              role="alert"
              className="mb-4 rounded-lg bg-destructive/10 px-4 py-3 text-sm text-destructive"
            >
              {selectionError}
            </p>
          )
        }
        onPhotoClick={handlePhotoClick}
        selection={selectionMode ? { selectedMediaIds, toggleSelection } : null}
        groupBy={groupBy}
        search={search}
        mediaType={mediaType}
        classification={classification}
      />
      {selectionMode && (
        <SelectionBar
          selectedCount={selectedMediaIds.size}
          isProcessing={deleteMutation.isPending}
          actions={[
            {
              label: 'Add to album',
              icon: <FolderPlus className="h-4 w-4" />,
              onClick: () => setShowAlbumPicker(true),
              disabled: selectedMediaIds.size === 0,
            },
            {
              label: 'Move to Trash',
              icon: <Trash2 className="h-4 w-4" />,
              onClick: () => setShowTrashConfirmation(true),
              destructive: true,
              disabled: selectedMediaIds.size === 0,
            },
          ]}
          onClear={clearSelection}
          onDone={cancelSelection}
        />
      )}
      <ManagedLightbox controller={lightbox} />
      {showAlbumPicker && selectedMediaIds.size > 0 && (
        <AddToAlbumModal
          mediaIds={Array.from(selectedMediaIds)}
          onClose={() => {
            setShowAlbumPicker(false)
            cancelSelection()
          }}
        />
      )}
      {showTrashConfirmation && (
        <ConfirmationDialog
          title={`Move ${selectedMediaIds.size} selected item${selectedMediaIds.size === 1 ? '' : 's'} to Trash?`}
          description="The selected media will leave your timelines and albums. You can restore it from Trash."
          confirmLabel="Move to Trash"
          isProcessing={deleteMutation.isPending}
          destructive
          onConfirm={() => deleteMutation.mutate(Array.from(selectedMediaIds))}
          onCancel={() => setShowTrashConfirmation(false)}
        />
      )}
    </div>
  )
}
