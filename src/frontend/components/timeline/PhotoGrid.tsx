import { mediaApi } from '../../api/media'
import type { Media } from '../../api/types'
import MediaTile from '../ui/MediaTile'

export interface PhotoGridSelection {
  selectedMediaIds: ReadonlySet<number>
  toggleSelection: (mediaId: number) => void
}

interface PhotoGridProps {
  media: Media[]
  onPhotoClick: (media: Media) => void
  selection: PhotoGridSelection | null
}

export default function PhotoGrid({ media, onPhotoClick, selection }: PhotoGridProps) {
  return (
    <div className="grid grid-cols-3 gap-[2px] pb-6 sm:grid-cols-4 md:grid-cols-5 md:gap-1 lg:grid-cols-6 xl:grid-cols-8">
      {media.map((item) => {
        const selected = selection ? selection.selectedMediaIds.has(item.id) : null
        return (
          <MediaTile
            key={item.id}
            media={item}
            thumbnailUrl={mediaApi.getThumbnailURL(item.id, 'normal')}
            selected={selected}
            onActivate={selection ? null : () => onPhotoClick(item)}
            onToggleSelect={selection ? () => selection.toggleSelection(item.id) : null}
            hoverPreview
          />
        )
      })}
    </div>
  )
}
