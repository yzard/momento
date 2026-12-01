import FaceCropImage from '../../components/faces/FaceCropImage'
import { useMemo, useState } from 'react'
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { AlertCircle, ChevronLeft, UsersRound } from 'lucide-react'
import { facesApi } from '../../api/faces'
import type { Media } from '../../api/types'
import { PageFrame, PageHeader } from '../../components/layout/PageLayout'
import PhotoGrid from '../../components/timeline/PhotoGrid'
import Button from '../../components/ui/Button'
import GlassSurface from '../../components/ui/GlassSurface'
import PageState from '../../components/ui/PageState'
import ManagedLightbox from '../../components/viewer/ManagedLightbox'
import { useAuth } from '../../hooks/useAuth'
import { useCollectionLightbox } from '../../hooks/useCollectionLightbox'
import { queryKeys } from '../../lib/queryKeys'

export default function FaceGroupDetail({
  faceGroupId,
  close,
  refreshThumbnails,
}: {
  faceGroupId: number
  close: () => void
  refreshThumbnails: (groupIds: readonly number[]) => void
}) {
  const { user } = useAuth()
  const queryClient = useQueryClient()
  const [selecting, setSelecting] = useState(false)
  const [selectedMedia, setSelectedMedia] = useState<Set<number>>(new Set())
  const [selectedFaces, setSelectedFaces] = useState<Set<number>>(new Set())
  const rejectionRequest = useMemo(
    () => ({
      requestId: crypto.randomUUID(),
      groupIds: [],
      faceGroupId,
      faceIds: [...selectedFaces],
    }),
    [faceGroupId, selectedFaces]
  )
  const lightbox = useCollectionLightbox()
  const groupQuery = useQuery({
    queryKey: queryKeys.faces.group(faceGroupId),
    queryFn: () => facesApi.getGroup({ faceGroupId }),
  })
  const rejection = useMutation({
    mutationFn: facesApi.reject,
    onSuccess: async () => {
      setSelecting(false)
      setSelectedMedia(new Set())
      setSelectedFaces(new Set())
      await queryClient.invalidateQueries({ queryKey: queryKeys.faces.all })
      const remaining = await facesApi.getGroup({ faceGroupId }).catch(() => null)
      if (!remaining || remaining.media.length === 0) close()
      else refreshThumbnails([faceGroupId])
    },
  })
  const toggleMedia = (mediaId: number) => {
    const adding = !selectedMedia.has(mediaId)
    setSelectedMedia((current) => {
      const next = new Set(current)
      if (adding) next.add(mediaId)
      else next.delete(mediaId)
      return next
    })
    const candidates = groupQuery.data?.faces.filter((face) => face.mediaId === mediaId) ?? []
    setSelectedFaces((current) => {
      const next = new Set(current)
      candidates.forEach((face) => {
        if (adding && candidates.length === 1) next.add(face.faceId)
        else next.delete(face.faceId)
      })
      return next
    })
  }
  const openMedia = (media: Media) => {
    const mediaIds = groupQuery.data?.media.map((groupMedia) => groupMedia.id) ?? []
    lightbox.open(media.id, mediaIds, groupQuery.data?.media.map((item) => item.assetVersion) ?? [])
  }

  const backLink = (
    <Button variant="plain" icon={<ChevronLeft className="h-4 w-4" />} onClick={close}>
      All faces
    </Button>
  )

  return (
    <div className="flex-1 overflow-y-auto scrollbar-thin scrollbar-thumb-muted-foreground/20 scrollbar-track-transparent">
      <PageFrame className="animate-fade-in">
        {groupQuery.data ? (
          <PageHeader
            title={`Face Group #${faceGroupId}`}
            description={`${groupQuery.data.group.mediaCount} media`}
            actions={
              <div className="flex flex-wrap gap-2">
                {backLink}
                {user?.role === 'admin' && groupQuery.data.media.length > 0 ? (
                  <Button
                    variant="glass"
                    aria-pressed={selecting}
                    disabled={rejection.isPending}
                    onClick={() => {
                      setSelecting((current) => !current)
                      setSelectedMedia(new Set())
                      setSelectedFaces(new Set())
                      rejection.reset()
                    }}
                  >
                    {selecting ? 'Cancel selection' : 'Select'}
                  </Button>
                ) : null}
              </div>
            }
          />
        ) : (
          <div className="pt-16 md:pt-6">{backLink}</div>
        )}
        {groupQuery.isLoading ? (
          <PageState
            kind="loading"
            title="Loading face group"
            description="Retrieving associated media..."
          />
        ) : null}
        {groupQuery.isError ? (
          <PageState
            kind="error"
            icon={<AlertCircle />}
            title="Unable to load face group"
            description="Try the request again."
            action={
              <Button variant="tinted" onClick={() => void groupQuery.refetch()}>
                Try again
              </Button>
            }
          />
        ) : null}
        {groupQuery.data ? (
          <>
            {groupQuery.data.media.length > 0 ? (
              <>
                <PhotoGrid
                  media={groupQuery.data.media}
                  onPhotoClick={openMedia}
                  selection={
                    user?.role === 'admin' && selecting
                      ? { selectedMediaIds: selectedMedia, toggleSelection: toggleMedia }
                      : null
                  }
                />
                {user?.role === 'admin' && selecting && selectedMedia.size > 0 && (
                  <GlassSurface
                    material="chrome"
                    className="sticky bottom-4 z-dock mt-6 space-y-3 rounded-lg p-4 shadow-float"
                  >
                    <p className="text-footnote glass-secondary">
                      Select the exact faces to exclude. Other faces in the same media will be kept.
                    </p>
                    <div className="flex gap-3 overflow-x-auto">
                      {groupQuery.data.faces
                        .filter((face) => selectedMedia.has(face.mediaId))
                        .map((face) => (
                          <label
                            key={face.faceId}
                            className="flex shrink-0 cursor-pointer flex-col items-center gap-1.5 text-caption glass-foreground"
                          >
                            <FaceCropImage
                              className="h-16 w-16 rounded-tile object-cover"
                              active={!lightbox.state}
                              source={face}
                              alt={`Face ${face.faceId} in media ${face.mediaId}`}
                            />
                            <span className="flex items-center gap-1.5">
                              <input
                                type="checkbox"
                                disabled={rejection.isPending}
                                checked={selectedFaces.has(face.faceId)}
                                onChange={() =>
                                  setSelectedFaces((current) => {
                                    const next = new Set(current)
                                    if (next.has(face.faceId)) next.delete(face.faceId)
                                    else next.add(face.faceId)
                                    return next
                                  })
                                }
                              />
                              Face #{face.faceId}
                            </span>
                          </label>
                        ))}
                    </div>
                    <div className="flex items-center justify-end gap-2">
                      <Button
                        variant="plain"
                        disabled={rejection.isPending}
                        onClick={() => {
                          setSelectedMedia(new Set())
                          setSelectedFaces(new Set())
                        }}
                      >
                        Clear
                      </Button>
                      <Button
                        variant="destructive"
                        disabled={rejection.isPending || selectedFaces.size === 0}
                        onClick={() => {
                          if (
                            window.confirm(
                              'Mark these detections as not faces for everyone? Media will be kept.'
                            )
                          )
                            rejection.mutate(rejectionRequest)
                        }}
                      >
                        Not a face ({selectedFaces.size})
                      </Button>
                    </div>
                    {rejection.isError && (
                      <p role="alert" className="text-callout text-destructive">
                        Could not exclude faces. Refresh the selection and try again.
                      </p>
                    )}
                  </GlassSurface>
                )}
              </>
            ) : (
              <PageState
                kind="empty"
                icon={<UsersRound />}
                title="No associated media"
                description="This face group has no accessible media."
              />
            )}
          </>
        ) : null}
      </PageFrame>
      <ManagedLightbox controller={lightbox} />
    </div>
  )
}
