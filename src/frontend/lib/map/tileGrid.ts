import type { BoundingBox, Cluster } from '../../api/map'

export const MAP_DEBOUNCE_MS = 250
// Request finer distance groups without changing the camera or saved viewport.
export const clusterZoom = (cameraZoom: number) => Math.min(20, cameraZoom + 3)
export const precisionBits = (zoom: number) => Math.min(40, 10 + 2 * Math.max(0, zoom - 5))
export interface Tile {
  p: number
  x: number
  y: number
}
export const tileId = (t: Tile) => [t.p, t.x, t.y].join('/')
const side = (p: number) => 2 ** ((p - 6) / 2)
function index(value: number, span: number, p: number) {
  return Math.min(side(p) - 1, Math.max(0, Math.floor((value / span + 0.5) * side(p))))
}
export function viewportTiles(b: BoundingBox, zoom: number): Tile[] {
  const p = precisionBits(zoom)
  const ranges: [number, number][] =
    b.west <= b.east
      ? [[b.west, b.east]]
      : [
          [b.west, 180],
          [-180, b.east],
        ]
  const tiles = new Map<string, Tile>()
  for (const [west, east] of ranges) {
    for (let y = index(b.south, 180, p); y <= index(b.north, 180, p); y++) {
      for (let x = index(west, 360, p); x <= index(east, 360, p); x++) {
        const t = { p, x, y }
        tiles.set(tileId(t), t)
      }
    }
  }
  return [...tiles.values()]
}
export function gapBoxes(tiles: Tile[]): Tile[][] {
  const missing = new Set(tiles.map(tileId))
  const boxes: Tile[][] = []
  for (const t of [...tiles].sort((a, b) => a.y - b.y || a.x - b.x)) {
    if (!missing.has(tileId(t))) continue
    const box: Tile[] = []
    let width = 1
    while (width < 16 && missing.has(tileId({ ...t, x: t.x + width }))) width++
    for (let y = t.y; box.length + width <= 16; y++) {
      const row = Array.from({ length: width }, (_, i) => ({ p: t.p, x: t.x + i, y }))
      if (!row.every((k) => missing.has(tileId(k)))) break
      for (const k of row) {
        missing.delete(tileId(k))
        box.push(k)
      }
    }
    boxes.push(box)
  }
  return boxes
}
export function boxBounds(box: Tile[]): BoundingBox {
  const first = box[0]!,
    last = box[box.length - 1]!
  const n = side(first.p)
  return {
    west: (first.x * 360) / n - 180,
    east: ((last.x + 1) * 360) / n - 180,
    south: (first.y * 180) / n - 90,
    north: ((last.y + 1) * 180) / n - 90,
  }
}
export function splitBox(box: Tile[], clusters: Cluster[]) {
  const result = new Map(box.map((t) => [tileId(t), [] as Cluster[]]))
  const last = box[box.length - 1]!
  for (const c of clusters) {
    const x = Math.min(index(c.lng, 360, last.p), last.x),
      y = Math.min(index(c.lat, 180, last.p), last.y)
    result.get(tileId({ p: last.p, x, y }))?.push(c)
  }
  return result
}
export function inside(b: BoundingBox, c: Cluster) {
  return (
    c.lat >= b.south &&
    c.lat <= b.north &&
    (b.west <= b.east ? c.lng >= b.west && c.lng <= b.east : c.lng >= b.west || c.lng <= b.east)
  )
}
