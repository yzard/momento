export const previewLimit = 8 * 1024 * 1024
export function metered() {
  const connection = (
    navigator as Navigator & { connection?: { saveData?: boolean; metered?: boolean } }
  ).connection
  return Boolean(connection?.saveData || connection?.metered)
}
export function allowUpgrade(renderedPixels: number, thumbnailSize: number) {
  return !metered() && renderedPixels > 0.75 * thumbnailSize
}
