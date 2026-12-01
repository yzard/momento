import { scheduler } from '../lib/mediaLoading/loadScheduler'
import { useState } from 'react'
import AlbumList from '../components/albums/AlbumList'
import AlbumView from '../components/albums/AlbumView'
import ManagedLightbox from '../components/viewer/ManagedLightbox'
import type { Album, Media } from '../api/types'
import { useLightbox } from '../hooks/useLightbox'
import { PageFrame } from '../components/layout/PageLayout'

export default function Albums() {
  const [selectedAlbumId, setSelectedAlbumId] = useState<number | null>(null)
  const lightbox = useLightbox()

  const handleAlbumClick = (album: Album) => {
    scheduler.beginGeneration()
    setSelectedAlbumId(album.id)
  }

  const handlePhotoClick = (media: Media, allMedia: Media[]) => {
    lightbox.open(
      media.id,
      allMedia.map((item) => item.id),
      allMedia.map((item) => item.assetVersion)
    )
  }

  return (
    <div className="flex-1 overflow-y-auto scrollbar-thin scrollbar-thumb-muted-foreground/20 scrollbar-track-transparent">
      <PageFrame className="animate-fade-in">
        {selectedAlbumId ? (
          <AlbumView
            albumId={selectedAlbumId}
            onBack={() => {
              scheduler.beginGeneration()
              setSelectedAlbumId(null)
            }}
            onPhotoClick={handlePhotoClick}
          />
        ) : (
          <AlbumList onAlbumClick={handleAlbumClick} />
        )}
      </PageFrame>
      <ManagedLightbox controller={lightbox} />
    </div>
  )
}
