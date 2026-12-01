import { useInViewport } from '../../hooks/useInViewport'
import { useScheduledAsset } from '../../hooks/useScheduledAsset'
import { facesApi, type FaceGroup, type FaceDetection } from '../../api/faces'

type Props = {
  active: boolean
  source: FaceGroup | FaceDetection
  revision?: number
  retry?: number
  onError?: () => void
  className: string
  alt: string
}
export default function FaceCropImage({
  source,
  active,
  revision = 0,
  retry = 0,
  onError,
  className,
  alt,
}: Props) {
  const { ref, visible } = useInViewport<HTMLImageElement>()
  const group = 'faceGroupId' in source
  const faceId = group ? source.representativeFaceId : source.faceId
  const version = group ? source.representativeCropVersion : source.cropVersion
  const crop = faceId != null && version != null ? { faceId, cropVersion: version } : null
  const path =
    group && !crop
      ? facesApi.getThumbnailURL({ faceGroupId: source.faceGroupId }) + '?revision=' + revision
      : '/api/v1/faces/detections/' + faceId + '/thumbnail'
  const url = useScheduledAsset(
    active && visible ? path : null,
    2,
    crop,
    'thumbnail',
    retry,
    onError
  )
  return (
    <img
      ref={ref}
      src={url}
      alt={alt}
      className={className}
      decoding="async"
      loading="lazy"
      onError={onError}
    />
  )
}
