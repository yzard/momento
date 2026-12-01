import { useLayoutEffect, useMemo } from 'react'
import { Marker } from 'react-leaflet'
import { DivIcon } from 'leaflet'
import { useScheduledAsset } from '../../hooks/useScheduledAsset'
import { mediaApi } from '../../api/media'
import { clusterIconSize, createClusterIconElement, updateClusterIconCount } from './clusterIcon'

interface ClusterMarkerProps {
  latitude: number
  longitude: number
  count: number
  representativeAssetVersion?: string | null
  representativeId: number | null
  selected?: boolean
  onClick?: () => void
}

export default function ClusterMarker({
  latitude,
  longitude,
  count,
  representativeId,
  representativeAssetVersion,
  selected,
  onClick,
}: ClusterMarkerProps) {
  const thumbnailUrl = representativeId ? mediaApi.getThumbnailURL(representativeId, 'tiny') : null
  const tiny = useScheduledAsset(
    thumbnailUrl,
    2,
    representativeId == null
      ? null
      : { mediaId: representativeId, assetVersion: representativeAssetVersion },
    'tiny'
  )
  const normal = useScheduledAsset(
    selected && representativeId ? mediaApi.getThumbnailURL(representativeId, 'normal') : null,
    2,
    representativeId == null
      ? null
      : { mediaId: representativeId, assetVersion: representativeAssetVersion },
    'thumbnail'
  )
  const element = useMemo(() => createClusterIconElement(null, 1), [])
  useLayoutEffect(() => {
    const url = normal ?? tiny
    if (!url) return
    const bubble = element.querySelector('.map-marker__bubble')!
    let image = bubble.querySelector('img')
    if (!image) {
      image = document.createElement('img')
      image.className = 'map-marker__image'
      image.alt = ''
      image.draggable = false
      bubble.replaceChildren(image)
    }
    image.src = url
  }, [element, tiny, normal])
  const icon = useMemo(
    () =>
      new DivIcon({
        className: '',
        iconSize: [clusterIconSize, clusterIconSize],
        iconAnchor: [clusterIconSize / 2, clusterIconSize / 2],
        popupAnchor: [0, -clusterIconSize / 2],
        html: element,
      }),
    [element]
  )
  useLayoutEffect(() => updateClusterIconCount(element, count), [element, count])

  return (
    <Marker
      position={[latitude, longitude]}
      icon={icon}
      eventHandlers={{
        click: () => onClick?.(),
      }}
    />
  )
}
