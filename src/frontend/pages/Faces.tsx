import { useCallback, useState } from 'react'
import { useLocation, useNavigate, useParams } from 'react-router-dom'
import CollectionOverlay from '../components/common/CollectionOverlay'
import FaceGroupDetail from './faces/FaceGroupDetail'
import FaceGroupList from './faces/FaceGroupList'

export default function Faces() {
  const { faceGroupId } = useParams()
  const [thumbnailRevisions, setThumbnailRevisions] = useState<ReadonlyMap<number, number>>(
    new Map()
  )
  const refreshThumbnails = useCallback((groupIds: readonly number[]) => {
    setThumbnailRevisions((current) => {
      const next = new Map(current)
      for (const id of groupIds) next.set(id, (next.get(id) ?? 0) + 1)
      return next
    })
  }, [])
  const navigate = useNavigate()
  const location = useLocation()
  const hasBackground = Boolean(location.state?.collectionBackground)
  const close = useCallback(() => {
    if (hasBackground) navigate(-1)
    else navigate('/faces', { replace: true })
  }, [hasBackground, navigate])

  return (
    <div className="relative flex min-h-0 flex-1">
      <div
        className="flex min-h-0 flex-1"
        style={{ visibility: faceGroupId ? 'hidden' : 'visible' }}
        aria-hidden={Boolean(faceGroupId)}
      >
        <FaceGroupList
          thumbnailRevisions={thumbnailRevisions}
          refreshThumbnails={refreshThumbnails}
        />
      </div>
      {faceGroupId && (
        <CollectionOverlay close={close}>
          <FaceGroupDetail
            key={faceGroupId}
            faceGroupId={Number(faceGroupId)}
            close={close}
            refreshThumbnails={refreshThumbnails}
          />
        </CollectionOverlay>
      )}
    </div>
  )
}
