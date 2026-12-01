import 'fake-indexeddb/auto'
import { it, expect, vi } from 'vitest'
import { IdbUnitStore } from '../../../../src/frontend/lib/mediaLoading/cache/idbUnitStore'
import { MapTileCache } from '../../../../src/frontend/lib/map/mapTileCache'
import { viewportTiles, tileId } from '../../../../src/frontend/lib/map/tileGrid'

const b = { west: 1, east: 2, south: 1, north: 2 }
it('reopens cached empty tiles and fetches only a missing column or a changed version', async () => {
  const store = new IdbUnitStore(() => 65536, 'map-hits')
  let version = 'v1'
  const fetch = vi.fn(async () => ({ mapVersion: version, clusters: [], totalCount: 0 }))
  let cache = new MapTileCache('alice', store, fetch)
  const show = vi.fn()
  await Promise.all([cache.load(b, 5, show), cache.load(b, 5, show)])
  expect(fetch).toHaveBeenCalledTimes(1)
  await cache.load(b, 6, show)
  await cache.load(b, 5, show)
  expect(fetch).toHaveBeenCalledTimes(2)
  cache.close()
  cache = new MapTileCache('alice', new IdbUnitStore(() => 65536, 'map-hits'), fetch)
  fetch.mockClear()
  await cache.check(async () => version)
  await cache.load({ ...b, west: 0 }, 4, show)
  expect(fetch).not.toHaveBeenCalled()
  await cache.load({ ...b, east: 92 }, 5, show)
  expect(fetch).toHaveBeenCalledTimes(1)
  expect(fetch.mock.calls[0]).toEqual([
    { west: 90, east: 180, north: 45, south: 0 },
    5,
    expect.anything(),
  ])
  version = 'v2'
  await cache.check(async () => version)
  const id = tileId(viewportTiles(b, 5)[0]!)
  expect(await store.readMapTile('alice', 'v1', id)).toBeUndefined()
  await cache.load(b, 5, show)
  expect(fetch).toHaveBeenCalledTimes(2)
  version = 'v3'
  await cache.load(b, 7, show)
  expect(await store.currentMapVersion('alice')).toBe('v3')
  expect(await store.readMapTile('alice', 'v2', id)).toBeUndefined()
})
it('expires legacy negatives after ten minutes', async () => {
  const store = new IdbUnitStore(() => 65536, 'legacy-hits')
  const fetch = vi.fn(async () => ({ clusters: [], totalCount: 0 }))
  const cache = new MapTileCache('alice', store, fetch)
  const time = vi.spyOn(Date, 'now').mockReturnValue(1000)
  try {
    await cache.load(b, 5, vi.fn())
    time.mockReturnValue(600999)
    await cache.load(b, 5, vi.fn())
    expect(fetch).toHaveBeenCalledTimes(1)
    time.mockReturnValue(601000)
    await cache.load(b, 5, vi.fn())
    expect(fetch).toHaveBeenCalledTimes(2)
  } finally {
    time.mockRestore()
  }
})

it('remembers a missing version endpoint for this login only', async () => {
  const { serverVersion } = await import('../../../../src/frontend/lib/map/mapVersion')
  const get = vi.fn().mockRejectedValue({ isAxiosError: true, response: { status: 404 } })
  expect(await serverVersion('older-login', get)).toBe('legacy')
  expect(await serverVersion('older-login', get)).toBe('legacy')
  expect(get).toHaveBeenCalledTimes(1)
  get.mockResolvedValue('new')
  expect(await serverVersion('new-login', get)).toBe('new')
})

it('discards a delayed box after a version check advances the active snapshot', async () => {
  const store = new IdbUnitStore(() => 65536, 'raced-map')
  let resolve!: (value: { mapVersion: string; clusters: []; totalCount: 0 }) => void
  const fetch = vi
    .fn()
    .mockImplementationOnce(
      () =>
        new Promise((r) => {
          resolve = r
        })
    )
    .mockResolvedValue({ mapVersion: 'v2', clusters: [], totalCount: 0 })
  const cache = new MapTileCache('ns', store, fetch)
  await cache.check(async () => 'v1')
  const first = cache.load(b, 5, vi.fn())
  await vi.waitFor(() => expect(fetch).toHaveBeenCalledTimes(1))
  await cache.check(async () => 'v2')
  const second = cache.load(b, 5, vi.fn())
  resolve({ mapVersion: 'v1', clusters: [], totalCount: 0 })
  await Promise.all([first, second])
  const id = tileId(viewportTiles(b, 5)[0]!)
  expect(await store.readMapTile('ns', 'v1', id)).toBeUndefined()
  expect(await store.readMapTile('ns', 'v2', id)).toBeDefined()
  expect(fetch).toHaveBeenCalledTimes(2)
})
