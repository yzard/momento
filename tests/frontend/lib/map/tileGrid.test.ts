import { it, expect } from 'vitest'
import {
  clusterZoom,
  precisionBits,
  viewportTiles,
  gapBoxes,
  boxBounds,
  splitBox,
} from '../../../../src/frontend/lib/map/tileGrid'
it('requests city cells at regional scale and caps detail at server zoom 20', () => {
  expect([2, 4, 5, 6, 17, 20].map(clusterZoom)).toEqual([5, 7, 8, 9, 20, 20])
  expect(precisionBits(clusterZoom(5))).toBe(16)
})

it('matches server precision, wraps longitude and clips pole and box edges', () => {
  expect(Array.from({ length: 22 }, (_, z) => precisionBits(z))).toEqual([
    10, 10, 10, 10, 10, 10, 12, 14, 16, 18, 20, 22, 24, 26, 28, 30, 32, 34, 36, 38, 40, 40,
  ])
  const visible = viewportTiles({ west: 179, east: -179, south: -90, north: 90 }, 6)
  expect(new Set(visible.map((t) => t.x))).toEqual(new Set([0, 7]))
  const boxes = gapBoxes(viewportTiles({ west: -180, east: 180, south: -90, north: 90 }, 6))
  expect(boxes.flat()).toHaveLength(64)
  expect(boxes.every((box) => box.length <= 16)).toBe(true)
  const box = boxes[0]!,
    b = boxBounds(box)
  const rows = splitBox(box, [
    { id: 'edge', lat: b.north, lng: b.east, count: 1, representativeId: 1 },
  ])
  expect([...rows.values()].flat()).toHaveLength(1)
  expect([...rows.values()].at(-1)).toHaveLength(1)
})
