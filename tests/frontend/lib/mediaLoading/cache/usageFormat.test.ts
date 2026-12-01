import { expect, it } from 'vitest'
import { usageFormat } from '../../../../../src/frontend/lib/mediaLoading/cache/usageFormat'
it.each([
  [0, '0 MiB'],
  [3.2, '3.2 MiB'],
  [10, '10 MiB'],
  [213, '213 MiB'],
  [1434, '1.4 GiB'],
])('formats %s MiB', (mib, text) => {
  expect(
    usageFormat(
      {
        bytes: Number(mib) * 1048576,
        mediaItems: 0,
        faceCrops: 0,
        mapTiles: 0,
        budgetBytes: 2 * 1024 ** 3,
      },
      2 * 1024 ** 3
    ).primary
  ).toBe(text + ' / 2 GiB')
})
it('labels the effective browser limit', () => {
  expect(
    usageFormat(
      { bytes: 0, mediaItems: 0, faceCrops: 0, mapTiles: 0, budgetBytes: 50 * 1048576 },
      512 * 1048576
    ).primary
  ).toBe('0 MiB / 50 MiB (browser limit)')
})
