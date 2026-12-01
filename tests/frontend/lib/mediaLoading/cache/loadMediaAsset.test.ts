import 'fake-indexeddb/auto'
import { Blob } from 'node:buffer'
import { afterEach, beforeEach, expect, it, vi } from 'vitest'
import { mediaApi } from '../../../../../src/frontend/api/media'
import { scheduler } from '../../../../../src/frontend/lib/mediaLoading/loadScheduler'
import * as session from '../../../../../src/frontend/lib/mediaLoading/loadSession'
import { mediaCache } from '../../../../../src/frontend/lib/mediaLoading/cache/mediaCache'
import {
  activateNamespace,
  currentNamespace,
} from '../../../../../src/frontend/lib/mediaLoading/cache/namespace'
import { loadMediaAsset } from '../../../../../src/frontend/lib/mediaLoading/cache/loadMediaAsset'
import {
  unitIdentity,
  type AssetRef,
  type Rep,
} from '../../../../../src/frontend/lib/mediaLoading/cache/unitKey'
const fetcher = vi.fn(async () => ({
  ok: true,
  status: 200,
  headers: new Headers(),
  blob: async () => new Blob(['bytes']),
}))
function load(version: string | null, rep: Rep, url: string) {
  return loadMediaAsset({
    url,
    ref: { mediaId: 71, assetVersion: version },
    rep,
    priority: rep === 'preview' ? 0 : 2,
    signal: new AbortController().signal,
  })
}
beforeEach(async () => {
  vi.stubGlobal('fetch', fetcher)
  fetcher.mockClear()
  URL.createObjectURL = vi.fn(() => 'blob:fixture')
  URL.revokeObjectURL = vi.fn()
  vi.spyOn(mediaApi, 'beginLoadSession').mockResolvedValue(undefined)
  vi.spyOn(mediaApi, 'endLoadSession').mockResolvedValue(undefined)
  await mediaCache.clear()
  activateNamespace(1, true)
  session.configure(true, 400)
})
afterEach(() => {
  scheduler.reset()
  vi.restoreAllMocks()
  vi.unstubAllGlobals()
})
it('serves persisted trash and normal reps without any queue, GET, begin or end', async () => {
  for (const rep of ['thumbnail', 'preview'] as const)
    (await load('v1', rep, '/trash/71/' + rep)).release()
  scheduler.end()
  scheduler.clearMemory()
  fetcher.mockClear()
  vi.mocked(mediaApi.endLoadSession).mockClear()
  const queue = vi.spyOn(scheduler, 'load')
  scheduler.beginGeneration()
  for (const rep of ['thumbnail', 'preview'] as const)
    (await load('v1', rep, '/media/71/' + rep)).release()
  scheduler.end()
  expect(queue).not.toHaveBeenCalled()
  expect(fetcher).not.toHaveBeenCalled()
  expect(mediaApi.beginLoadSession).not.toHaveBeenCalled()
  expect(mediaApi.endLoadSession).not.toHaveBeenCalled()
})
it('fetches only missing reps and new versions; deletes the old login on logout', async () => {
  ;(await load('old', 'thumbnail', '/t')).release()
  ;(await load('old', 'thumbnail', '/t')).release()
  ;(await load('old', 'preview', '/p')).release()
  expect(fetcher).toHaveBeenCalledTimes(2)
  ;(await load('new', 'thumbnail', '/t')).release()
  expect(fetcher).toHaveBeenCalledTimes(3)
  const old = unitIdentity(currentNamespace()!, { mediaId: 71, assetVersion: 'old' })!
  expect(await mediaCache.read(old.unitKey, 'preview')).toBeTruthy()
  scheduler.reset()
  activateNamespace(2, true)
  ;(await load('old', 'thumbnail', '/t')).release()
  expect(fetcher).toHaveBeenCalledTimes(4)
  expect(await mediaCache.read(old.unitKey, 'thumbnail')).toBeUndefined()
})
it('commits a complete body when navigation cancels its last consumer', async () => {
  const signal = new AbortController()
  const body = new Blob(['complete'])
  fetcher.mockImplementationOnce(async () => ({
    ok: true,
    status: 200,
    headers: new Headers({ 'Content-Length': String(body.size) }),
    blob: async () => {
      signal.abort()
      return body
    },
  }))
  const ref = { mediaId: 71, assetVersion: 'received' }
  const key = unitIdentity(currentNamespace()!, ref)!.unitKey
  await expect(
    loadMediaAsset({ ref, url: '/preview', priority: 4, rep: 'preview', signal: signal.signal })
  ).rejects.toThrow('Load cancelled')
  await vi.waitFor(async () =>
    expect((await mediaCache.read(key, 'preview'))?.size).toBe(body.size)
  )
  scheduler.clearMemory()
  ;(await load('received', 'preview', '/preview')).release()
  expect(fetcher).toHaveBeenCalledOnce()
})

it('does not republish an evicted unit after a delayed network body', async () => {
  let finish!: () => void
  const pending = new Promise<void>((resolve) => {
    finish = resolve
  })
  fetcher.mockImplementationOnce(async () => ({
    ok: true,
    status: 200,
    headers: new Headers(),
    blob: async () => {
      await pending
      return new Blob(['late'])
    },
  }))
  const request = load('evicted', 'preview', '/preview')
  await vi.waitFor(() => expect(fetcher).toHaveBeenCalledOnce())
  await mediaCache.clear()
  finish()
  ;(await request).release()
  expect(await mediaCache.usage()).toBe(0)
})
it('keeps unversioned assets in memory only', async () => {
  ;(await load(null, 'thumbnail', '/t')).release()
  ;(await load(null, 'thumbnail', '/t')).release()
  expect(fetcher).toHaveBeenCalledOnce()
  expect(await mediaCache.usage()).toBe(0)
})
it('falls back to memory when IndexedDB cannot open', async () => {
  vi.resetModules()
  vi.spyOn(indexedDB, 'open').mockImplementation(() => {
    throw Error('unavailable')
  })
  const { activateNamespace } =
    await import('../../../../../src/frontend/lib/mediaLoading/cache/namespace')
  const { loadMediaAsset } =
    await import('../../../../../src/frontend/lib/mediaLoading/cache/loadMediaAsset')
  activateNamespace(3, true)
  const request = {
    ref: { mediaId: 7, assetVersion: 'v' },
    rep: 'thumbnail',
    url: '/fallback',
    priority: 2,
    signal: new AbortController().signal,
  } as const
  ;(await loadMediaAsset(request)).release()
  ;(await loadMediaAsset(request)).release()
  expect(fetcher).toHaveBeenCalledOnce()
})

it('loads a marker tiny thumbnail from the representative unit without a second blob', async () => {
  const ns = currentNamespace()!
  const marker = {
    id: 'cell',
    lat: 1,
    lng: 1,
    count: 1,
    representativeId: 71,
    representativeAssetVersion: 'v',
  }
  ;(await load('v', 'tiny', '/media/71/thumbnail/tiny')).release()
  scheduler.clearMemory()
  await mediaCache.deleteMapTilesExcept(ns, 'm1', undefined)
  await mediaCache.putMapTile(ns, 'm1', '10/1/1', [marker], Date.now())
  const bytes = await mediaCache.usage()
  const [cluster] = (await mediaCache.readMapTile(ns, 'm1', '10/1/1'))!.clusters
  fetcher.mockClear()
  ;(await load(cluster!.representativeAssetVersion!, 'tiny', '/media/71/thumbnail/tiny')).release()
  expect(fetcher).not.toHaveBeenCalled()
  expect(await mediaCache.usage()).toBe(bytes)
})

it.each(['face', 'place'])(
  'shares a %s thumbnail and reads only the listed version on revisit',
  async (kind) => {
    const ref = (version: string): AssetRef =>
      kind === 'face'
        ? { faceId: 71, cropVersion: version }
        : { mediaId: 71, assetVersion: version }
    const url =
      kind === 'face' ? '/api/v1/faces/detections/71/thumbnail' : '/api/v1/media/71/thumbnail'
    const fetchRef = async (version: string) => {
      ;(
        await loadMediaAsset({
          ref: ref(version),
          url,
          priority: 2,
          rep: 'thumbnail',
          signal: new AbortController().signal,
        })
      ).release()
    }
    await fetchRef('A')
    scheduler.clearMemory()
    const queue = vi.spyOn(scheduler, 'load')
    await fetchRef('A')
    expect(queue).not.toHaveBeenCalled()
    expect(fetcher).toHaveBeenCalledTimes(1)
    const reads = vi.spyOn(mediaCache, 'read')
    await fetchRef('B')
    scheduler.clearMemory()
    await fetchRef('B')
    expect(fetcher).toHaveBeenCalledTimes(2)
    expect(queue).toHaveBeenCalledTimes(1)
    expect(reads.mock.calls.map(([key]) => key)).toEqual(
      Array(2).fill(unitIdentity(currentNamespace()!, ref('B'))!.unitKey)
    )
  }
)

it('displays a same-version normal thumbnail on a tiny miss without writing a tiny to disk', async () => {
  ;(await load('v1', 'thumbnail', '/normal')).release()
  scheduler.clearMemory()
  fetcher.mockClear()
  ;(await load('v1', 'tiny', '/tiny')).release()
  const key = unitIdentity(currentNamespace()!, { mediaId: 71, assetVersion: 'v1' })!.unitKey
  expect(await mediaCache.read(key, 'tiny')).toBeUndefined()
  expect(fetcher).not.toHaveBeenCalled()
  ;(await load('v2', 'tiny', '/tiny')).release()
  expect(fetcher).toHaveBeenCalledTimes(1)
})
